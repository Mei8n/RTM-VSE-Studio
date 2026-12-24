package jp.rtmvvvf;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Own only direct children of this JVM. Never search by process name. */
final class StudioChildren {
    private static final Set<Process> children = new HashSet<>();
    private static boolean closing;
    private static final ScheduledExecutorService watchdog =
        Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "Studio child timeout");
            t.setDaemon(true);
            return t;
        });
    static {
        Runtime.getRuntime().addShutdownHook(new Thread(StudioChildren::shutdown, "Studio child cleanup"));
    }

    static String ffmpeg(){
        File local = new File(ProjectBar.studioDirectory(), "ffmpeg.exe");
        return local.isFile() ? local.getAbsolutePath() : "ffmpeg";
    }
    static Process start(ProcessBuilder pb) throws IOException {
        File temp = new File(System.getProperty("java.io.tmpdir"));
        if (temp.isDirectory()) pb.directory(temp);
        Process p = pb.start();
        synchronized (children) {
            if (!closing) {
                children.add(p);
                return p;
            }
        }
        p.destroyForcibly();
        throw new IOException("Studio is closing");
    }

    // Covers blocked read/write as well as waitFor().
    static ScheduledFuture<?> limit(Process p, int seconds){
        return watchdog.schedule(() -> { if(p.isAlive()) p.destroyForcibly(); },seconds,TimeUnit.SECONDS);
    }
    static void finish(Process p){
        if(p.isAlive()) p.destroyForcibly();
        try { p.waitFor(750, TimeUnit.MILLISECONDS); }
        catch(InterruptedException e){ Thread.currentThread().interrupt(); }
        for(Closeable c:new Closeable[]{p.getOutputStream(),p.getInputStream(),p.getErrorStream()})
            try { c.close(); } catch(IOException ignored) {}
        synchronized(children){ children.remove(p); }
    }
    private static void shutdown(){
        Process[] list;
        synchronized(children){
            closing=true;
            list=children.toArray(new Process[0]);
        }
        for(Process p:list) if(p.isAlive()) p.destroyForcibly();
        for(Process p:list) try{p.waitFor(750,TimeUnit.MILLISECONDS);}
        catch(InterruptedException e){Thread.currentThread().interrupt();break;}
    }
}
