package dev.bapp;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Read-only navigation and display data shared by the screen and headless tests. */
public final class TabletRoster {
    public enum Filter {
        ALL,
        OWNED,
        MISSING,
        VARIANT,
        FAVORITES
    }

    public static final int PAGE = 12;
    private final List<String> all = RoleLifecycle.designs();

    public interface CollectionData {
        List<String> collected();
    }

    private final CollectionData progress;
    private Filter filter = Filter.ALL;
    private List<String> visible = all;
    private int index;
    private Predicate<String> search = id -> true;
    private Set<String> favorites = Set.of();

    public enum School {
        ANY,
        ABYDOS,
        GEHENNA,
        MILLENNIUM,
        ARIUS,
        OTHER
    }

    private School school = School.ANY;

    public School school() {
        return school;
    }

    private static final Map<String, School> SCHOOLS = loadSchools();

    /**
     * Historical records can outlive a catalogue entry. Keep their IDs visible without inventing a
     * replacement.
     */
    public static Component name(String id, ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return id == null || id.isBlank()
                    ? Component.translatable(Bapp.ID + ".album.unknownPartner")
                    : Component.literal(id);
        }
        String full = stack.getHoverName().getString();
        String suffix = Component.translatable(Bapp.ID + ".album.suffix").getString();
        return Component.literal(
                !suffix.isBlank() && full.endsWith(suffix)
                        ? full.substring(0, full.length() - suffix.length()).strip()
                        : full);
    }

    private static Map<String, School> loadSchools() {
        try (var input = TabletRoster.class.getResourceAsStream("/bapp/schools.json")) {
            if (input == null) {
                return null;
            }
            var data =
                    JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8))
                            .getAsJsonObject();
            var map = new HashMap<String, School>();
            data.entrySet()
                    .forEach(
                            e -> {
                                var school =
                                        School.valueOf(
                                                e.getValue()
                                                        .getAsString()
                                                        .toUpperCase(Locale.ROOT));
                                if (school == School.ANY
                                        || !Bapp.PLUSHIES.containsKey(e.getKey())
                                        || !TabletAccess.base(e.getKey()).equals(e.getKey())) {
                                    throw new IllegalArgumentException(
                                            "Invalid school assignment: " + e);
                                }
                                map.put(e.getKey(), school);
                            });
            return Map.copyOf(map);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public School academy(String id) {
        if (SCHOOLS != null) {
            return SCHOOLS.getOrDefault(base(id), School.OTHER);
        }
        return switch (base(id)) {
            case "shiroko", "hoshino", "serika", "nonomi", "ayane" -> School.ABYDOS;
            case "hina", "mutsuki", "haruka", "kayoko", "aru", "ako", "chinatsu", "iori" ->
                    School.GEHENNA;
            case "yuuka", "koyuki", "rio", "noa", "toki", "asuna", "karin", "neru", "akane" ->
                    School.MILLENNIUM;
            case "atsuko", "saori", "hiyori", "misaki" -> School.ARIUS;
            default -> School.OTHER;
        };
    }

    public void refine(School school, Predicate<String> query, Set<String> favorites) {
        this.school = school;
        this.search = query;
        this.favorites = Set.copyOf(favorites);
        filter(filter);
    }

    public TabletRoster(CollectionData progress) {
        this.progress = progress;
    }

    public int position() {
        return index;
    }

    public int filteredSize() {
        return visible.size();
    }

    public void step(int delta) {
        if (!visible.isEmpty()) {
            index = Math.floorMod(index + delta, visible.size());
        }
    }

    public int total() {
        return all.size();
    }

    public int pages() {
        return Math.max(1, (visible.size() + PAGE - 1) / PAGE);
    }

    public int page() {
        return index / PAGE;
    }

    public Filter filter() {
        return filter;
    }

    public String selected() {
        return visible.isEmpty() ? null : visible.get(index);
    }

    public List<String> cards() {
        return visible.subList(page() * PAGE, Math.min(visible.size(), (page() + 1) * PAGE));
    }

    public void filter(Filter next) {
        String before = selected();
        filter = next;
        visible =
                all.stream()
                        .filter(search)
                        .filter(id -> school == School.ANY || school == academy(id))
                        .filter(
                                id ->
                                        switch (next) {
                                            case FAVORITES -> favorites.contains(id);
                                            case ALL -> true;
                                            case OWNED -> progress.collected().contains(id);
                                            case MISSING -> !progress.collected().contains(id);
                                            case VARIANT -> !base(id).equals(id);
                                        })
                        .toList();
        index = before == null ? 0 : Math.max(0, visible.indexOf(before));
    }

    public void turn(int step) {
        index = Math.clamp(page() + step, 0, pages() - 1) * PAGE;
    }

    public void select(int cell) {
        if (cell >= 0 && cell < cards().size()) {
            index = page() * PAGE + cell;
        }
    }

    public String base(String id) {
        return TabletAccess.base(id);
    }

    public List<String> related() {
        String current = selected();
        if (current == null) {
            return List.of();
        }
        return all.stream()
                .filter(id -> !id.equals(current) && base(id).equals(base(current)))
                .toList();
    }

    public void jump(String id) {
        if (!all.contains(id)) {
            return;
        }
        school = School.ANY;
        search = id2 -> true;
        filter(Filter.ALL);
        index = all.indexOf(id);
    }
}
