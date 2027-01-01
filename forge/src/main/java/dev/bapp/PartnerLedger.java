package dev.bapp;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.fml.ModList;

/** Server thread only. One overworld ledger, never an incomplete writer of NeoForge schema 3. */
final class PartnerLedger extends SavedData {
    static final String NAME = Bapp.ID + "_forge_companions";
    private static final int SCHEMA = 2;
    final CompoundTag parcels;
    final CompoundTag history;
    final Map<UUID, Set<UUID>> automatic = new HashMap<>();

    void index(UUID id, CompoundTag parcel) {
        if ("auto".equals(parcel.getString("kind")) || parcel.hasUUID("ticket")) {
            automatic
                    .computeIfAbsent(parcel.getUUID("to"), ignored -> new LinkedHashSet<>())
                    .add(id);
        }
    }

    CompoundTag anchor(UUID id) {
        return anchors.getCompound(id.toString());
    }

    private final UUID world;
    private final CompoundTag identities;
    private final Map<UUID, NavigableSet<UUID>> byOwner = new HashMap<>();

    private final Map<UUID, NavigableSet<UUID>> bySender = new HashMap<>();

    private void indexSender(UUID id, UUID sender) {
        bySender.computeIfAbsent(sender, k -> new TreeSet<>()).add(id);
    }

    void rememberSender(UUID id, UUID sender) {
        var row = identity(id);
        var senders = row.getCompound("senders");
        senders.putBoolean(sender.toString(), true);
        row.put("senders", senders);
        indexSender(id, sender);
        setDirty();
    }

    Set<UUID> sentBy(UUID sender) {
        var result = new TreeSet<UUID>();
        var known = bySender.get(sender);
        if (known != null) {
            result.addAll(known);
        }
        for (var entry : history.getList(sender.toString(), 10)) {
            var letter = (CompoundTag) entry;
            if (letter.getBoolean("sent")) {
                result.add(letter.getUUID("serial"));
            }
        }
        return result;
    }

    private void indexOwner(UUID id, UUID owner) {
        byOwner.computeIfAbsent(owner, ignored -> new TreeSet<>()).add(id);
    }

    Collection<UUID> ownedBy(UUID player) {
        var ids = byOwner.get(player);
        return ids == null ? List.of() : Collections.unmodifiableSet(ids);
    }

    void unlink(UUID id) {
        var owner = identity(id).getUUID("owner");
        var ids = byOwner.get(owner);
        ids.remove(id);
        if (ids.isEmpty()) {
            byOwner.remove(owner);
        }
        for (var key : identity(id).getCompound("senders").getAllKeys()) {
            var sender = UUID.fromString(key);
            var sent = bySender.get(sender);
            if (sent != null && sent.remove(id) && sent.isEmpty()) {
                bySender.remove(sender);
            }
        }
        identities.remove(id.toString());
        record(id, "unlink");
        for (String key : new HashSet<>(history.getAllKeys())) {
            var list = history.getList(key, 10);
            list.removeIf(t -> id.equals(((CompoundTag) t).getUUID("serial")));
            if (list.isEmpty()) {
                history.remove(key);
            }
        }
        setDirty();
    }

    void transfer(UUID id, UUID owner) {
        var row = identity(id);
        var previous = row.getUUID("owner");
        if (previous.equals(owner)) {
            return;
        }
        var old = byOwner.get(previous);
        old.remove(id);
        if (old.isEmpty()) {
            byOwner.remove(previous);
        }
        row.putUUID("owner", owner);
        indexOwner(id, owner);
        setDirty();
    }

    private final CompoundTag anchors;
    private final Map<String, UUID> positions = new HashMap<>();
    private final CompoundTag quarantine;
    private final ListTag journal = new ListTag();
    private static final int JOURNAL_LIMIT = 128;

    // Diagnostic trail only. The parcel and its ticket remain the authority for recovery.
    void record(UUID id, String action) {
        var entry = new CompoundTag();
        entry.putUUID("serial", id);
        entry.putString("action", action);
        entry.putLong("time", System.currentTimeMillis());
        if (journal.size() == JOURNAL_LIMIT) {
            journal.remove(0);
        }
        journal.add(entry);
        setDirty();
    }

    String lastAction(UUID id) {
        for (int i = journal.size() - 1; i >= 0; i--) {
            var entry = journal.getCompound(i);
            if (id.equals(entry.getUUID("serial"))) {
                return entry.getString("action") + "@" + entry.getLong("time");
            }
        }
        return "none";
    }

    private boolean queued(UUID owner, UUID id) {
        var parcel = parcels.getCompound(id.toString());
        return parcel.hasUUID("to")
                && owner.equals(parcel.getUUID("to"))
                && ("auto".equals(parcel.getString("kind")) || parcel.hasUUID("ticket"));
    }

    // Never remove a parcel, item, receipt, identity, or quarantine record.
    int cleanup(boolean apply) {
        int stale = 0;
        for (var owners = automatic.entrySet().iterator(); owners.hasNext(); ) {
            var entry = owners.next();
            for (var ids = entry.getValue().iterator(); ids.hasNext(); ) {
                if (queued(entry.getKey(), ids.next())) {
                    continue;
                }
                stale++;
                if (apply) {
                    ids.remove();
                }
            }
            if (apply && entry.getValue().isEmpty()) {
                owners.remove();
            }
        }
        return stale;
    }

    // A structurally valid envelope may still contain a different item or an obsolete receipt.
    void verifyParcels(ServerLevel world) {
        for (String key : parcels.getAllKeys()) {
            var parcel = parcels.getCompound(key);
            var stack =
                    ItemStack.parse(world.registryAccess(), parcel.getCompound("stack"))
                            .orElse(ItemStack.EMPTY);
            require(
                    UUID.fromString(key).equals(Partners.id(stack)) && authentic(stack),
                    "escrow item " + key);
        }
    }

    String audit(ServerLevel world) {
        int invalid = 0, overlap = 0, missing = 0;
        for (String key : parcels.getAllKeys()) {
            var id = UUID.fromString(key);
            var parcel = parcels.getCompound(key);
            if (!contains(id) || !PartnerMail.valid(parcel, identity(id).getUUID("owner"))) {
                invalid++;
                continue;
            }
            var stack =
                    ItemStack.parse(world.registryAccess(), parcel.getCompound("stack"))
                            .orElse(ItemStack.EMPTY);
            if (!id.equals(Partners.id(stack)) || !authentic(stack)) {
                invalid++;
            }
            var to = parcel.getUUID("to");
            if (queued(to, id) && !automatic.getOrDefault(to, Set.of()).contains(id)) {
                missing++;
            }
            if (placed(id)) {
                overlap++;
            }
        }
        for (var entry : frames.entrySet()) {
            UUID id = entry.getKey();
            if (entry.getValue().size() > 1
                    || !contains(id)
                    || placed(id)
                    || parcels.contains(id.toString())) {
                overlap++;
            }
        }
        for (String key : identities.getAllKeys()) {
            var id = UUID.fromString(key);
            var owner = identity(id).getUUID("owner");
            if (!byOwner.containsKey(owner) || !byOwner.get(owner).contains(id)) {
                invalid++;
            }
        }
        int stale = cleanup(false);
        return " inconsistent="
                + (invalid + overlap + missing + stale)
                + " invalid="
                + invalid
                + " overlap="
                + overlap
                + " missingQueue="
                + missing
                + " stale="
                + stale;
    }

    PartnerLedger() {
        world = UUID.randomUUID();
        parcels = new CompoundTag();
        history = new CompoundTag();
        identities = new CompoundTag();
        anchors = new CompoundTag();
        quarantine = new CompoundTag();
        setDirty();
    }

    private static void require(boolean valid, String field) {
        if (!valid) {
            throw new IllegalStateException("Invalid Forge companion ledger: " + field);
        }
    }

    private static void serial(String key) {
        require(UUID.fromString(key).toString().equals(key), "noncanonical UUID");
    }

    PartnerLedger(CompoundTag root) {
        require(
                root.contains("storage_schema", Tag.TAG_INT)
                        && root.getInt("storage_schema") == SCHEMA
                        && "forge".equals(root.getString("loader"))
                        && root.contains("minimum_reader", Tag.TAG_INT)
                        && root.getInt("minimum_reader") == root.getInt("storage_schema")
                        && "complete".equals(root.getString("migration_state"))
                        && !root.getString("last_writer").isBlank()
                        && root.hasUUID("world"),
                "header");
        for (String name : List.of("roles", "identities", "anchors", "quarantine")) {
            require(root.contains(name, Tag.TAG_COMPOUND), name);
        }
        var roles = root.getCompound("roles");
        require(!roles.isEmpty(), "missing role history");
        RoleLifecycle.validateHistory(roles);
        world = root.getUUID("world");
        require(root.contains("parcels", 10) && root.contains("history", 10), "mail");
        parcels = root.getCompound("parcels").copy();
        history = root.getCompound("history").copy();
        identities = root.getCompound("identities").copy();
        anchors = root.getCompound("anchors").copy();
        quarantine = root.getCompound("quarantine").copy();
        if (root.contains("recentActions")) {
            require(
                    root.get("recentActions") instanceof ListTag list
                            && list.size() <= JOURNAL_LIMIT
                            && (list.isEmpty() || list.getElementType() == Tag.TAG_COMPOUND),
                    "journal");
            for (var tag : root.getList("recentActions", Tag.TAG_COMPOUND)) {
                var entry = (CompoundTag) tag;
                require(
                        entry.hasUUID("serial")
                                && entry.getString("action").matches("[a-z_]{1,32}")
                                && entry.contains("time", Tag.TAG_LONG),
                        "journal entry");
                journal.add(entry.copy());
            }
        }
        for (String key : identities.getAllKeys()) {
            serial(key);
            var row = identities.getCompound(key);
            PartnerLife.check(row);
            require(!row.contains("receipt") || row.hasUUID("receipt"), "receipt");
            require(
                    row.hasUUID("owner") && roles.contains(row.getString("role"), Tag.TAG_COMPOUND),
                    key);
            indexOwner(UUID.fromString(key), row.getUUID("owner"));
            for (var sender : row.getCompound("senders").getAllKeys()) {
                if (row.getCompound("senders").getBoolean(sender)) {
                    indexSender(UUID.fromString(key), UUID.fromString(sender));
                }
            }
        }
        for (String key : history.getAllKeys()) {
            serial(key);
            require(
                    history.get(key) instanceof ListTag list
                            && list.size() <= 8
                            && list.getElementType() == 10,
                    "history");
            for (var entry : history.getList(key, 10)) {
                require(((CompoundTag) entry).hasUUID("serial"), "history serial");
            }
        }
        for (String key : parcels.getAllKeys()) {
            serial(key);
            var m = parcels.getCompound(key);
            require(
                    contains(UUID.fromString(key))
                            && !anchors.contains(key)
                            && PartnerMail.valid(m, identities.getCompound(key).getUUID("owner")),
                    "parcel " + key);
            index(UUID.fromString(key), m);
        }
        for (String key : anchors.getAllKeys()) {
            serial(key);
            var pos = anchors.getCompound(key);
            String dim = pos.getString("dimension");
            require(
                    identities.contains(key)
                            && ResourceLocation.tryParse(dim) != null
                            && pos.contains("pos", Tag.TAG_LONG)
                            && positions.put(dim + "@" + pos.getLong("pos"), UUID.fromString(key))
                                    == null,
                    "anchor " + key);
        }
        for (String key : quarantine.getAllKeys()) {
            require(quarantine.contains(key, Tag.TAG_COMPOUND), "quarantine " + key);
        }
        if (!roles.equals(RoleLifecycle.history())) {
            setDirty();
        }
    }

    private static Path marker(Path file) {
        return file.resolveSibling(NAME + ".id");
    }

    private static UUID worldId(Path file) throws IOException {
        var id = marker(file);
        require(Files.isRegularFile(id) && Files.size(id) == 36, "missing or invalid world marker");
        String text = Files.readString(id);
        serial(text);
        return UUID.fromString(text);
    }

    static void preflight(Path data) {
        for (String suffix :
                List.of(
                        "_companions.dat",
                        "_journal",
                        "_fabric_companions.dat",
                        "_fabric_companions.id")) {
            require(
                    Files.notExists(data.resolve(Bapp.ID + suffix)),
                    "Foreign companion data: " + suffix);
        }
        var file = data.resolve(NAME + ".dat");
        if (Files.notExists(file) && Files.notExists(marker(file))) {
            return;
        }
        try {
            var root = NbtIo.readCompressed(file, NbtAccounter.create(512L * 1024 * 1024));
            int version = NbtUtils.getDataVersion(root, -1);
            require(
                    version > 0
                            && version
                                    <= SharedConstants.getCurrentVersion()
                                            .getDataVersion()
                                            .getVersion(),
                    "missing or newer Minecraft DataVersion");
            checked(root.getCompound("data"), file);
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException(
                    "Restore the complete Forge companion backup: " + file, e);
        }
    }

    private static PartnerLedger checked(CompoundTag root, Path file) {
        var ledger = new PartnerLedger(root);
        try {
            require(ledger.world.equals(worldId(file)), "world marker mismatch");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return ledger;
    }

    static PartnerLedger fresh(Path file) {
        require(
                Files.notExists(file) && Files.notExists(marker(file)),
                "refusing empty replacement");
        return new PartnerLedger();
    }

    static PartnerLedger get(ServerLevel level) {
        var server = level.getServer();
        return open(
                server.overworld().getDataStorage(),
                server.getWorldPath(LevelResource.ROOT).resolve("data"));
    }

    static PartnerLedger open(DimensionDataStorage storage, Path data) {
        return storage.computeIfAbsent(
                new Factory<PartnerLedger>(
                        () -> fresh(data.resolve(NAME + ".dat")),
                        (root, provider) -> checked(root, data.resolve(NAME + ".dat")),
                        DataFixTypes.SAVED_DATA_COMMAND_STORAGE),
                NAME);
    }

    @Override
    public CompoundTag save(CompoundTag root, HolderLookup.Provider provider) {
        root.putInt("storage_schema", SCHEMA);
        root.putInt("minimum_reader", SCHEMA);
        root.putString("migration_state", "complete");
        root.putString("loader", "forge");
        root.putString(
                "last_writer",
                ModList.get()
                        .getModContainerById(Bapp.ID)
                        .orElseThrow()
                        .getModInfo()
                        .getVersion()
                        .toString());
        root.putUUID("world", world);
        root.put("roles", RoleLifecycle.history());
        root.put("identities", identities.copy());
        root.put("anchors", anchors.copy());
        root.put("history", history.copy());
        root.put("parcels", parcels.copy());
        root.put("quarantine", quarantine.copy());
        if (!journal.isEmpty()) {
            root.put("recentActions", journal.copy());
        }
        return root;
    }

    // Publish a complete snapshot before marking it clean. Never replace a foreign ledger.
    @Override
    public void save(File target, HolderLookup.Provider provider) {
        if (!isDirty()) {
            return;
        }
        Path file = target.toPath();
        try {
            var envelope = NbtUtils.addCurrentDataVersion(new CompoundTag());
            envelope.put("data", save(new CompoundTag(), provider));
            var temp = Files.createTempFile(file.getParent(), NAME, ".tmp");
            try {
                NbtIo.writeCompressed(envelope, temp);
                if (Files.notExists(file) && Files.notExists(marker(file))) {
                    Files.writeString(
                            marker(file), world.toString(), StandardOpenOption.CREATE_NEW);
                } else {
                    require(
                            Files.isRegularFile(file) && world.equals(worldId(file)),
                            "world changed");
                }
                Files.move(
                        temp,
                        file,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
                setDirty(false);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot save Forge companion ledger", e);
        }
    }

    CompoundTag identity(UUID id) {
        return identities.getCompound(id.toString());
    }

    int size() {
        return identities.size();
    }

    String summary() {
        return "BAPP identities="
                + size()
                + " placed="
                + anchors.size()
                + " loadedFrameIds="
                + frames.size()
                + " parcels="
                + parcels.size()
                + " quarantine="
                + quarantine.size()
                + " journal="
                + journal.size()
                + " queued="
                + automatic.values().stream().mapToInt(Set::size).sum();
    }

    String inspect(UUID id) {
        var parcel = parcels.getCompound(id.toString());
        return "BAPP "
                + id
                + " active="
                + contains(id)
                + " placed="
                + placed(id)
                + " loadedFrame="
                + framed(id)
                + " desk="
                + (parcel.isEmpty() ? "none" : parcel.getString("kind"))
                + " pending="
                + parcel.hasUUID("ticket")
                + " latest="
                + lastAction(id);
    }

    boolean contains(UUID id) {
        return identities.contains(id.toString());
    }

    void register(UUID id, UUID owner, String role) {
        require(
                !contains(id) && RoleLifecycle.interactive(role),
                "duplicate or unknown registration");
        identities.put(id.toString(), CompanionIdentity.entry(owner, role));
        indexOwner(id, owner);
        record(id, "register");
    }

    void flush(ServerLevel level) {
        setDirty();
        save(
                level.getServer()
                        .getWorldPath(LevelResource.ROOT)
                        .resolve("data")
                        .resolve(NAME + ".dat")
                        .toFile(),
                level.registryAccess());
    }

    boolean matches(ItemStack stack) {
        var id = Partners.id(stack);
        return id != null && !parcels.contains(id.toString()) && authentic(stack);
    }

    boolean authentic(ItemStack stack) {
        var id = Partners.id(stack);
        return id != null
                && Partners.numbered(stack)
                && PartnerMail.receipt(identity(id), stack)
                && CompanionIdentity.matches(
                        identities.getCompound(id.toString()),
                        CompanionIdentity.read(stack, CompanionIdentity.HOLDER),
                        Partners.role(stack));
    }

    // Loaded frames only. Their saved stack remains the authority.
    private final Map<UUID, Set<UUID>> frames = new HashMap<>();

    boolean framed(UUID id) {
        return frames.containsKey(id);
    }

    void frame(UUID entity, ItemStack stack, boolean present) {
        if (!Partners.numbered(stack)) {
            return;
        }
        var id = Partners.id(stack);
        if (present) {
            frames.computeIfAbsent(id, k -> new HashSet<>()).add(entity);
        } else {
            var set = frames.get(id);
            if (set != null && set.remove(entity) && set.isEmpty()) {
                frames.remove(id);
            }
        }
    }

    boolean placed(UUID id) {
        return anchors.contains(id.toString());
    }

    private static String key(ServerLevel level, BlockPos pos) {
        return level.dimension().location() + "@" + pos.asLong();
    }

    UUID occupant(ServerLevel level, BlockPos pos) {
        return positions.get(key(level, pos));
    }

    boolean at(UUID id, ServerLevel level, BlockPos pos) {
        return id.equals(occupant(level, pos));
    }

    void place(ItemStack stack, ServerLevel level, BlockPos pos) {
        var id = Partners.id(stack);
        require(matches(stack) && !placed(id) && occupant(level, pos) == null, "invalid placement");
        var location = new CompoundTag();
        location.putString("dimension", level.dimension().location().toString());
        location.putLong("pos", pos.asLong());
        anchors.put(id.toString(), location);
        positions.put(key(level, pos), id);
        setDirty();
    }

    void remove(UUID id, ServerLevel level, BlockPos pos) {
        if (id != null && at(id, level, pos)) {
            anchors.remove(id.toString());
            positions.remove(key(level, pos));
            setDirty();
        }
    }

    void preserve(CompoundTag data, ServerLevel level, BlockPos pos) {
        var record = new CompoundTag();
        record.putString("dimension", level.dimension().location().toString());
        record.putLong("pos", pos.asLong());
        record.put("payload", data.copy());
        quarantine.put(UUID.randomUUID().toString(), record);
        setDirty();
    }
}
