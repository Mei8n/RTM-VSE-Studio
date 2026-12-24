"""Standalone RTM-VSE Studio build. Python 3.8+ and JDK 8 or later."""
import argparse, os, re, shutil, subprocess, tempfile, zipfile
from pathlib import Path

ROOT=Path(__file__).resolve().parent
JAR='RTM-VSE-Studio.jar'

def compile_java(dst,classpath,files):
    compiler=['javac'] if shutil.which('javac') else ['java','-m','jdk.compiler/com.sun.tools.javac.Main']
    subprocess.run(compiler+['-source','8','-target','8','-Xlint:-options','-proc:none','-encoding','UTF-8',
             '-classpath',str(classpath),'-d',str(dst)]+[str(p) for p in files],check=True)

def control_js():
    java=Path('src/jp/rtmvvvf/Drive.java').read_text(encoding='utf-8')
    body=java.split('// BEGIN CONTROL')[1].split('// END CONTROL')[0]
    helpers=''
    for k in ('limit','play','motorScale'):
        m=re.search(r'static (?:double|boolean) ('+k+r'\(.*?\)\{[^}]*\})',java)
        helpers+='  function '+m[1].replace('double t=', 'var t=').replace('double ','')+'\n'
    return helpers+re.sub(r'\b(double|int) ', 'var ',body).rstrip()+'\n'

def package(classes,path):
    with zipfile.ZipFile(path,'w',zipfile.ZIP_DEFLATED) as z:
        z.writestr('META-INF/MANIFEST.MF','Manifest-Version: 1.0\r\nMain-Class: jp.rtmvvvf.Studio\r\nImplementation-Title: RTM-VSE Studio\r\nImplementation-Version: 0.10.2-fix1\r\n\r\n')
        for p in sorted(classes.rglob('*.class')):
            if p.read_bytes()[6:8]!=bytes([0,52]):raise ValueError('not a Java 8 class: '+str(p))
            z.write(p,p.relative_to(classes).as_posix())
        z.write('bank.json')
        z.writestr('control.js',control_js())
        for p in sorted(Path('orders').glob('*.json'))+sorted(Path('gauges').glob('*')):
            if p.is_file():z.write(p,p.as_posix())
        with zipfile.ZipFile('lib/gson.jar') as g:
            for k in g.namelist():
                if k.startswith('com/google/gson/') and k.endswith('.class'):z.writestr(k,g.read(k))
        z.write('GSON-LICENSE.txt','META-INF/GSON-LICENSE.txt')

def main():
    os.chdir(ROOT)
    parser=argparse.ArgumentParser()
    parser.add_argument('--test',action='store_true',help='Run the offline Studio smoke tests')
    args=parser.parse_args()
    with tempfile.TemporaryDirectory(dir='.') as temp:
        tmp=Path(temp);classes=tmp/'classes';classes.mkdir()
        compile_java(classes,'lib/gson.jar',sorted(Path('src').rglob('*.java')))
        staged=tmp/JAR
        package(classes,staged)
        if args.test:
            tests=tmp/'tests';tests.mkdir()
            compile_java(tests,staged,sorted(Path('tests').rglob('*.java')))
            cp=os.pathsep.join([str(staged),str(tests)])
            checks=[('FileDialogTest',[]),('Studio102Test',[]),('HeldStartTest',[]),('ProjectOpenTest',[str(tmp.resolve())]),('StudioBundleTest',[]),('Studio101Test',[]),('LegacyMediaTest',[]),('RevisionTest',[])]
            if Path('projects/Q-225.vsestudio').is_file():
                checks.append(('SyncQTest',['check']))
            for app,params in checks:
                subprocess.run(['java','-Djava.awt.headless=true','-cp',cp,'jp.rtmvvvf.'+app]+params,check=True)
        os.replace(staged,JAR)
    print('Built '+JAR)
if __name__=='__main__':main()
