package dev.bapp;

import java.util.List;
import net.minecraft.nbt.CompoundTag;

/** Client projection. Page sizes belong to each transport, not the layout. */
public record TabletView(
        List<String> collected,
        List<String> learned,
        List<CompoundTag> companions,
        List<CompoundTag> desk,
        String offhand,
        Cursor cursor)
        implements TabletRoster.CollectionData {
    public enum Reply {
        OPEN,
        REFRESH,
        DONE,
        FAILED,
        PARTNERS,
        MAIL,
        BUSY
    }

    public record Cursor(
            Reply reply,
            int partner,
            int partners,
            int mail,
            int messages,
            int request,
            String featured,
            int homeTotal,
            int homeMessages) {
        public Cursor(
                Reply reply,
                int partner,
                int partners,
                int mail,
                int messages,
                int request,
                String featured,
                int homeTotal) {
            this(reply, partner, partners, mail, messages, request, featured, homeTotal, messages);
        }
    }

    public Reply reply() {
        return cursor.reply();
    }

    public TabletView mergePage(TabletView old) {
        if (reply() != Reply.MAIL && reply() != Reply.PARTNERS) {
            return this;
        }
        boolean partners = reply() == Reply.PARTNERS;
        var a = partners ? this : old;
        var b = partners ? old : this;
        return new TabletView(
                a.collected.isEmpty() ? old.collected : a.collected,
                old.learned,
                a.companions,
                b.desk,
                a.offhand,
                new Cursor(
                        reply(),
                        a.cursor.partner,
                        a.cursor.partners,
                        b.cursor.mail,
                        b.cursor.messages,
                        cursor.request,
                        a.cursor.featured,
                        a.cursor.homeTotal,
                        b.cursor.homeMessages));
    }
}
