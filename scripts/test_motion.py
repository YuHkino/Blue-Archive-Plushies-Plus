"""Motion resources and the actual renderer transform, without launching a client."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest
from motion_resources import validate_motions, NS
from test_tablet_input import handler

ROOT = Path(__file__).resolve().parents[1]
RESOURCES = ROOT / 'src/main/resources'

HARNESS = r'''
import dev.bapp.core.*;
import com.google.gson.*;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.nio.file.*;
public class MotionTransformCheck {
    static class PoseStack {
        Matrix4f matrix=new Matrix4f();
        void translate(double x,double y,double z) { matrix.translate((float)x,(float)y,(float)z); }
        void scale(float x,float y,float z) { matrix.scale(x,y,z); }
        void mulPose(Quaternionf q) { matrix.rotate(q); }
    }
    enum Axis {
        XP,YP,ZP;
        Quaternionf rotationDegrees(float degrees) {
            float a=(float)Math.toRadians(degrees);
            return switch(this) {
                case XP -> new Quaternionf().rotationX(a);
                case YP -> new Quaternionf().rotationY(a);
                case ZP -> new Quaternionf().rotationZ(a);
            };
        }
    }
    // TRANSFORM
    static double[] reference(double[] p,MotionClip.Pose pose) {
        var o=pose.pivot(); var s=pose.scale(); var r=pose.rotation(); var t=pose.position();
        double[] v={(p[0]-o.x()/16)*s.x(),(p[1]-o.y()/16)*s.y(),(p[2]-o.z()/16)*s.z()};
        double[] angles={r.x(),r.y(),r.z()};
        for(int axis=0;axis<3;axis++) {
            int a=(axis+1)%3,b=(axis+2)%3;
            double angle=Math.toRadians(angles[axis]),c=Math.cos(angle),sn=Math.sin(angle),x=v[a],y=v[b];
            v[a]=c*x-sn*y; v[b]=sn*x+c*y;
        }
        v[0]+=(o.x()+t.x())/16; v[1]+=(o.y()+t.y())/16; v[2]+=(o.z()+t.z())/16;
        return v;
    }
    static void check(MotionClip.Pose root,MotionClip.Pose child,double[] point) {
        var stack=new PoseStack();
        transform(stack,root);
        if(child!=null) transform(stack,child);
        var actual=stack.matrix.transformPosition(new Vector3f((float)point[0],(float)point[1],(float)point[2]));
        var expected=reference(child==null?point:reference(point,child),root);
        if(Math.abs(actual.x-expected[0])+Math.abs(actual.y-expected[1])+Math.abs(actual.z-expected[2])>0.00005)
            throw new AssertionError("Transform differs from XYZ reference");
    }
    enum Direction {
        SOUTH,WEST,NORTH,EAST,UP,DOWN;
        Direction getAxis() { return this; }
        boolean isHorizontal() { return ordinal()<4; }
    }
    static void frames() {
        for(var face:Direction.values()) for(int turn=0;turn<8;turn++) {
            int pitch=face==Direction.UP?-90:face==Direction.DOWN?90:0;
            int yaw=face.isHorizontal()?face.ordinal()*90:0;
            var p=new PoseStack();
            p.mulPose(Axis.XP.rotationDegrees(pitch));
            p.mulPose(Axis.YP.rotationDegrees(180-yaw));
            p.mulPose(Axis.ZP.rotationDegrees(turn*45));
            var outward=p.matrix.transformDirection(new Vector3f(0,0,-1));
            framePose(p,face);
            var front=p.matrix.transformDirection(new Vector3f(0,0,-1));
            var up=p.matrix.transformDirection(new Vector3f(0,1,0));
            if((face.isHorizontal()?front:up).distance(outward)>.00001
                    || (!face.isHorizontal() && turn==0 && front.z<.99999)
                    || (!face.isHorizontal() && p.matrix.transformPosition(new Vector3f(.5f,0,.5f)).length()>.00001))
                throw new AssertionError("Frame orientation or seat "+face+" "+turn);
        }
        for(var face:new Direction[]{Direction.UP,Direction.DOWN}) for(int step=0;step<8;step++) {
            double angle=step*Math.PI/4;
            double dx=Math.sin(angle),dz=-Math.cos(angle);
            int turn=rotationFor(face,dx,dz,0);
            var p=new PoseStack();
            p.mulPose(Axis.XP.rotationDegrees(face==Direction.UP?-90:90));
            p.mulPose(Axis.YP.rotationDegrees(180));
            p.mulPose(Axis.ZP.rotationDegrees(turn*45));
            framePose(p,face);
            var front=p.matrix.transformDirection(new Vector3f(0,0,-1));
            if(front.distance(new Vector3f((float)dx,0,(float)dz))>.00001)
                throw new AssertionError("Frame did not face player "+face+" "+step+" -> "+turn+" actual="+front);
        }
        if(rotationFor(Direction.UP,0,0,90)!=6 || rotationFor(Direction.DOWN,0,0,90)!=2)
            throw new AssertionError("Centered player yaw fallback");
    }
    public static void main(String[] args) throws Exception {
        frames();
        var gson=new Gson();
        int checked=0;
        for(String target:new String[]{"haruka","rio"}) {
            var doc=JsonParser.parseString(Files.readString(Path.of(args[0],"motions/sakurono_"+target+".json"))).getAsJsonObject();
            var clip=gson.fromJson(doc.getAsJsonObject("action").get("clip"),MotionClip.class);
            for(double time=0;time<clip.seconds();time+=1.0/16) {
                var root=clip.root().sample(time);
                check(root,null,new double[]{.25,.75,.9}); checked++;
                for(var part:clip.parts()) {
                    check(root,part.track().sample(time),new double[]{.27,1.1,.73}); checked++;
                }
            }
        }
        var pose=new MotionClip.Pose(new MotionClip.Vec(8,6,5),new MotionClip.Vec(1,3,-2),
                new MotionClip.Vec(27,38,-49),new MotionClip.Vec(1.3,.6,2));
        check(pose,pose,new double[]{.2,.4,.9});
        System.out.println("Verified "+checked+" sampled transforms and mixed-axis composition");
    }
}
'''


MOTIONS = (ROOT / '.local/private-motions/bapp' if os.getenv('BAPP_PRIVATE_MOTIONS') == '1'
           else RESOURCES / ('bapp/test' if os.getenv('BAPP_SYNTHETIC_MOTIONS') == '1' else 'bapp'))


class MotionTests(unittest.TestCase):
    def read(self, path):
        if path.startswith('bapp/motions'):
            return (MOTIONS / path[5:]).read_bytes()
        return (RESOURCES / path).read_bytes()

    def test_checkout_eol(self):
        for eol in (b'\n', b'\r\n'):
            validate_motions(lambda p: self.read(p).replace(b'\r\n', b'\n').replace(b'\n', eol))
        with self.assertRaises(ValueError):
            validate_motions(lambda p: b'{"version":1,"version":1,"files":[]}' if p=='bapp/motions.json' else self.read(p))

    def test_catalogue_and_locales(self):
        actions = validate_motions(self.read)
        self.assertEqual([a['targets'] for a in actions], [['haruka'], ['rio']])
        self.assertTrue(all(a['playback'] == 'ONCE' for a in actions))

    def test_budget_and_defaults(self):
        index = json.loads(self.read('bapp/motions.json'))
        index.pop('capacity', None)
        validate_motions(lambda p: json.dumps(index).encode() if p=='bapp/motions.json' else self.read(p))
        for field, value in [('capacity',1),('capacity',13),('capacity',True),('version',1.5)]:
            with self.subTest(field=field,value=value), self.assertRaises(ValueError):
                validate_motions(lambda p: json.dumps({**index,field:value}).encode()
                                 if p=='bapp/motions.json' else self.read(p))

    def test_reject_reordered_model(self):
        path = 'assets/' + NS + '/models/block/haruka.json'
        data = json.loads(self.read(path))
        data['elements'].reverse()
        with self.assertRaises(ValueError):
            validate_motions(lambda p: json.dumps(data).encode() if p == path else self.read(p))

    def test_reject_part_range_and_duplicate_keys(self):
        path = 'bapp/motions/sakurono_haruka.json'
        for bad in ('range', 'keys', 'version', 'universal'):
            data = json.loads(self.read(path))
            clip = data['action']['clip']
            if bad == 'range': clip['parts'][0]['end'] = 99999
            if bad == 'keys': clip['root']['position'] *= 2
            if bad == 'version': data['version'] = 2
            if bad == 'universal': data['action']['targets'] = ['*']
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                validate_motions(lambda p: json.dumps(data).encode() if p == path else self.read(p))

    def test_renderer_transform(self):
        cache = Path(os.environ.get('GRADLE_USER_HOME', ROOT / '.gradle-home')) / 'caches/modules-2/files-2.1'
        jars = [next((cache / group).rglob('*.jar')) for group in ('org.joml/joml', 'com.google.code.gson/gson')]
        java_home = os.environ.get('JAVA_HOME')
        def tool(name):
            return str(Path(java_home) / 'bin' / (name + ('.exe' if os.name == 'nt' else ''))) if java_home else shutil.which(name)
        source = (ROOT / 'common/minecraft-1.21.1/src/main/java/dev/bapp/client/MotionModels.java').read_text(encoding='utf8')
        start = source.index('    static void transform(')
        # Reuse brace extraction against a temporary signature, without changing the method body.
        method = handler(source[start:].replace('static void transform(', '@Override public boolean transform(', 1), 'transform')
        method = method.replace('@Override public boolean transform(', 'static void transform(', 1)
        renderer = (ROOT / 'neoforge/src/main/java/dev/bapp/client/PlushRenderer.java').read_text(encoding='utf8')
        frame = handler(renderer.replace('private static void framePose(', '@Override public boolean framePose('), 'framePose')
        method += '\n' + frame.replace('@Override public boolean', 'static void').replace('net.minecraft.core.Direction','Direction')
        placement = (ROOT / 'neoforge/src/main/java/dev/bapp/FramePlacement.java').read_text(encoding='utf8')
        rotation = handler(placement.replace('static int rotationFor(', '@Override public boolean rotationFor('), 'rotationFor')
        method += '\n' + rotation.replace('@Override public boolean rotationFor(', 'static int rotationFor(')
        with tempfile.TemporaryDirectory(prefix='bapp-motion-math-') as folder:
            path = Path(folder) / 'MotionTransformCheck.java'
            path.write_text(HARNESS.replace('// TRANSFORM', method), encoding='utf8')
            classpath = os.pathsep.join(map(str, jars))
            core = ROOT / 'common/src/main/java/dev/bapp/core'
            subprocess.run([tool('javac'), '--release', '21', '-encoding', 'UTF-8', '-cp', classpath,
                            '-d', folder, str(core/'MotionClip.java'), str(core/'Dance.java'), str(path)], check=True)
            subprocess.run([tool('java'), '-cp', folder + os.pathsep + classpath,
                            'MotionTransformCheck', str(MOTIONS)], check=True)


if __name__ == '__main__':
    unittest.main()
