package dev.bapp;

import com.google.gson.Gson;
import dev.bapp.core.MusicWheel;
import java.io.Reader;
import java.util.Map;

/** Versioned linear motion export, shared by validation and the classpath catalogue. */
public record MotionDraft(int version, MusicWheel.Action action) {
    public MotionDraft {
        if (version!=1 || action==null || action.clip()==null)
            throw new IllegalArgumentException("Expected a version 1 motion");
    }

    public static MusicWheel.Action read(Reader input, Map<String,Integer> modelSizes) {
        MotionDraft draft;
        try {
            draft = new Gson().fromJson(input, MotionDraft.class);
        } catch (RuntimeException e) {
            // Gson wraps record constructor failures, including unsupported versions.
            throw new IllegalArgumentException("Invalid motion draft",e);
        }
        if (draft==null) throw new IllegalArgumentException("Empty motion");
        var action = draft.action;
        var clip=action.clip();
        if(clip.seconds()>120 || clip.parts().size()>1024)
            throw new IllegalArgumentException("Motion limits exceeded");
        var tracks=new java.util.ArrayList<dev.bapp.core.MotionClip.Track>();
        tracks.add(clip.root());
        clip.parts().forEach(p->tracks.add(p.track()));
        int keys=0;
        for(var track:tracks) {
            for(var channel:java.util.List.of(track.position(),track.rotation(),track.scale())) {
                keys+=channel.size();
                for(var key:channel) {
                    var v=key.value();
                    if(Math.max(Math.abs(v.x()),Math.max(Math.abs(v.y()),Math.abs(v.z())))>4096)
                        throw new IllegalArgumentException("Motion vector too large");
                }
            }
        }
        if(keys>10000) throw new IllegalArgumentException("Too many motion keys");
        for (String target : action.targets()) {
            if (target.equals("*")) continue;
            Integer size = modelSizes.get(target);
            if (size==null || action.clip().parts().stream().anyMatch(p -> p.end()>size))
                throw new IllegalArgumentException("Incompatible target: "+target);
        }
        return action;
    }
}
