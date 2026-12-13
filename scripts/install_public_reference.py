"""Build the exact public ADK reference locally. Author: Sandeep Belgavi."""
from pathlib import Path
import os, subprocess
ROOT=Path(__file__).resolve().parents[1]
REV='6352c400e995d77c5ab3e3ba1e155395377f9a21'
URL='https://github.com/redbus-labs/adk-java.git'
DEST=ROOT/'tmp/public-reference-adk'
def run(args,cwd=ROOT):
    return subprocess.run(args,cwd=cwd,check=True,text=True)
def main():
    DEST.parent.mkdir(exist_ok=True)
    if not DEST.exists():run(['git','clone',URL,str(DEST)])
    remote=subprocess.check_output(['git','remote','get-url','origin'],cwd=DEST,text=True).strip()
    if remote!=URL:raise RuntimeError('Unexpected reference remote')
    dirty=subprocess.check_output(['git','status','--porcelain'],cwd=DEST,text=True).strip()
    if dirty:raise RuntimeError('Reference checkout has changes; preserve them before rebuilding')
    run(['git','fetch','origin',REV],DEST);run(['git','checkout','--detach',REV],DEST)
    assert subprocess.check_output(['git','rev-parse','HEAD'],cwd=DEST,text=True).strip()==REV
    run(['mvn.cmd' if os.name=='nt' else 'mvn','-B','-ntp','-pl','core','-am',
         '-Dmaven.test.skip=true','-Dcheckstyle.skip','-Dspotless.skip','-Denforcer.skip','install'],DEST)
    print('Pinned reference installed; now run mvn -Ppublic-reference test.')
    print('Upstream tests were not run; this is a source build, not upstream certification.')
if __name__=='__main__':main()
