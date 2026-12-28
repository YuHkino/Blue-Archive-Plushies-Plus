"""Run shared motion acceptance cases through the actual Java and Python readers."""
import copy
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest
from motion_resources import validate_motions, NS

ROOT = Path(__file__).resolve().parents[1]
SAMPLES = ROOT/'src/main/resources/bapp/test/motion_validation.json'
HARNESS = r'''
package dev.bapp;
import java.nio.file.*;
import java.io.*;
import java.util.*;
public class MotionValidationCheck {
    public static void main(String[] args) throws Exception {
        for(String line:Files.readAllLines(Path.of(args[0]))) {
            int split=line.indexOf(' ');
            boolean accepted;
            try {
                var doc=MotionDraft.parse(new StringReader(line.substring(split+1)));
                if(line.startsWith("index ")) MotionDraft.capacity(doc);
                else MotionDraft.read(doc,Map.of("rio",158));
                accepted=true;
            } catch(RuntimeException e) { accepted=false; }
            System.out.println(accepted);
        }
    }
}
'''


class MotionValidationTests(unittest.TestCase):
    def test_shared_acceptance_cases(self):
        fixture=json.loads(SAMPLES.read_bytes())
        cases=[]
        for case in fixture['cases']:
            doc=copy.deepcopy(fixture[case['scope']])
            if 'path' in case:
                node=doc
                for key in case['path'][:-1]: node=node[key]
                if case.get('remove'): del node[case['path'][-1]]
                else: node[case['path'][-1]]=case['value']
            raw=json.dumps(doc,separators=(',',':'))
            if case.get('duplicate'): raw=raw.replace('"version":1','"version":1,"version":1',1)
            cases.append((case,raw))
        cache=Path(os.environ.get('GRADLE_USER_HOME',ROOT/'.gradle-home'))/'caches/modules-2/files-2.1'
        gson=next((cache/'com.google.code.gson/gson/2.10.1').rglob('*.jar'))
        java_home=os.environ.get('JAVA_HOME')
        def tool(name):
            return str(Path(java_home)/'bin'/(name+('.exe' if os.name=='nt' else ''))) if java_home else shutil.which(name)
        with tempfile.TemporaryDirectory(prefix='bapp-motion-validation-') as folder:
            folder=Path(folder)
            harness=folder/'MotionValidationCheck.java'
            harness.write_text(HARNESS,encoding='utf8')
            inputs=folder/'cases.txt'
            inputs.write_text(''.join(c['scope']+' '+raw+'\n' for c,raw in cases),encoding='utf8')
            core=ROOT/'common/src/main/java/dev/bapp/core'
            subprocess.run([tool('javac'),'--release','21','-encoding','UTF-8','-cp',str(gson),'-d',str(folder),
                            str(core/'Dance.java'),str(core/'MotionClip.java'),str(core/'MusicWheel.java'),
                            str(ROOT/'common/minecraft-1.21.1/src/main/java/dev/bapp/MotionDraft.java'),str(harness)],check=True)
            result=subprocess.run([tool('java'),'-cp',str(folder)+os.pathsep+str(gson),'dev.bapp.MotionValidationCheck',str(inputs)],
                                  check=True,capture_output=True,text=True)
        java=result.stdout.splitlines()
        self.assertEqual(len(java),len(cases),result.stdout)
        base=ROOT/'src/main/resources'
        for (case,raw),accepted in zip(cases,java):
            def read(path):
                if path=='bapp/motions.json':
                    return raw.encode() if case['scope']=='index' else json.dumps(fixture['index']).encode()
                if path=='bapp/motions/turn.json':
                    return raw.encode() if case['scope']=='action' else json.dumps(fixture['action']).encode()
                if '/lang/' in path:
                    labels=json.loads((base/path).read_bytes())
                    labels[NS+'.motion.action.turn']='Turn'
                    return json.dumps(labels).encode()
                return (base/path).read_bytes()
            try:
                validate_motions(read)
                python=True
            except (ValueError,KeyError,TypeError,AttributeError): python=False
            with self.subTest(case=case['name']):
                self.assertEqual(accepted=='true',case['accept'],'Java')
                self.assertEqual(python,case['accept'],'Python')
        print('Verified',len(cases),'shared Java/Python motion cases')


if __name__=='__main__': unittest.main()
