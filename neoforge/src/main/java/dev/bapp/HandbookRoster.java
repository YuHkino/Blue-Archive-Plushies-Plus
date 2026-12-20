package dev.bapp;

import java.util.List;

/** Read-only navigation shared by the screen and headless tests. */
public final class HandbookRoster {
    public enum Filter { ALL, OWNED, MISSING, VARIANT }
    public static final int PAGE=12;
    private final List<String> all=List.copyOf(Bapp.PLUSHIES.keySet());
    public final HandbookItem.Progress progress;
    private Filter filter=Filter.ALL;
    private List<String> visible=all;
    private int index;

    public HandbookRoster(HandbookItem.Progress progress) { this.progress=progress; }
    public int total() { return all.size(); }
    public int pages() { return Math.max(1,(visible.size()+PAGE-1)/PAGE); }
    public int page() { return index/PAGE; }
    public Filter filter() { return filter; }
    public String selected() { return visible.isEmpty() ? null : visible.get(index); }
    public List<String> cards() {
        return visible.subList(page()*PAGE,Math.min(visible.size(),(page()+1)*PAGE));
    }
    public void filter(Filter next) {
        String before=selected();
        filter=next;
        visible=all.stream().filter(id -> switch(next) {
            case ALL -> true;
            case OWNED -> progress.collected().contains(id);
            case MISSING -> !progress.collected().contains(id);
            case VARIANT -> HeldBuffs.variants().containsKey(id);
        }).toList();
        index=before==null ? 0 : Math.max(0,visible.indexOf(before));
    }
    public void turn(int step) { index=Math.clamp(page()+step,0,pages()-1)*PAGE; }
    public void select(int cell) {
        if (cell>=0 && cell<cards().size()) index=page()*PAGE+cell;
    }
    public String base(String id) { return HeldBuffs.variants().getOrDefault(id,id); }
    public List<String> related() {
        String current=selected();
        if (current==null) return List.of();
        return all.stream().filter(id -> !id.equals(current) && base(id).equals(base(current))).toList();
    }
    public void jump(String id) {
        if (!all.contains(id)) return;
        filter(Filter.ALL);
        index=all.indexOf(id);
    }
}
