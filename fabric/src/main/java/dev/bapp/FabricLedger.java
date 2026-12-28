package dev.bapp;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

/** Server thread only. One overworld ledger, never an incomplete writer of NeoForge schema 3. */
final class FabricLedger extends SavedData {
    static final String NAME=CompanionIdentity.FABRIC_FILE;
    private static final int SCHEMA=1;
    private final UUID world;
    private final CompoundTag identities;
    private final CompoundTag anchors;
    private final Map<String,UUID> positions=new HashMap<>();
    private final CompoundTag quarantine;

    FabricLedger() {
        world=UUID.randomUUID();
        identities=new CompoundTag();
        anchors=new CompoundTag();
        quarantine=new CompoundTag();
        setDirty();
    }

    private static void require(boolean valid,String field) {
        if(!valid) throw new IllegalStateException("Invalid Fabric companion ledger: "+field);
    }

    private static void serial(String key) {
        require(UUID.fromString(key).toString().equals(key),"noncanonical UUID");
    }

    FabricLedger(CompoundTag root) {
        require(root.contains("storage_schema",Tag.TAG_INT) && root.getInt("storage_schema")==SCHEMA
                && root.contains("minimum_reader",Tag.TAG_INT) && root.getInt("minimum_reader")==SCHEMA
                && "complete".equals(root.getString("migration_state"))
                && !root.getString("last_writer").isBlank() && root.hasUUID("world"),"header");
        for(String name:List.of("roles","identities","anchors","quarantine"))
            require(root.contains(name,Tag.TAG_COMPOUND),name);
        var roles=root.getCompound("roles");
        require(!roles.isEmpty(),"missing role history");
        RoleLifecycle.validateHistory(roles);
        world=root.getUUID("world");
        identities=root.getCompound("identities").copy();
        anchors=root.getCompound("anchors").copy();
        quarantine=root.getCompound("quarantine").copy();
        for(String key:identities.getAllKeys()) {
            serial(key);
            var row=identities.getCompound(key);
            require(row.hasUUID("owner") && roles.contains(row.getString("role"),Tag.TAG_COMPOUND),key);
        }
        for(String key:anchors.getAllKeys()) {
            var pos=anchors.getCompound(key);
            String dim=pos.getString("dimension");
            require(identities.contains(key) && ResourceLocation.tryParse(dim)!=null
                    && pos.contains("pos",Tag.TAG_LONG) && positions.put(dim+"@"+pos.getLong("pos"),UUID.fromString(key))==null,"anchor "+key);
        }
        for(String key:quarantine.getAllKeys())
            require(quarantine.contains(key,Tag.TAG_COMPOUND),"quarantine "+key);
        if(!roles.equals(RoleLifecycle.history())) setDirty();
    }

    private static Path marker(Path file) { return file.resolveSibling(NAME+".id"); }

    private static UUID worldId(Path file) throws IOException {
        var id=marker(file);
        require(Files.isRegularFile(id) && Files.size(id)==36,"missing or invalid world marker");
        String text=Files.readString(id);
        serial(text);
        return UUID.fromString(text);
    }

    static void preflight(Path data) {
        var file=data.resolve(NAME+".dat");
        if(Files.notExists(file) && Files.notExists(marker(file))) return;
        try {
            var root=NbtIo.readCompressed(file,NbtAccounter.create(512L*1024*1024));
            int version=NbtUtils.getDataVersion(root,-1);
            require(version>0 && version<=net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion(),
                    "missing or newer Minecraft DataVersion");
            checked(root.getCompound("data"),file);
        } catch(IOException | RuntimeException e) {
            throw new IllegalStateException("Restore the complete Fabric companion backup: "+file,e);
        }
    }

    private static FabricLedger checked(CompoundTag root,Path file) {
        var ledger=new FabricLedger(root);
        try {
            require(ledger.world.equals(worldId(file)),"world marker mismatch");
        } catch(IOException e) { throw new UncheckedIOException(e); }
        return ledger;
    }

    static FabricLedger fresh(Path file) {
        require(Files.notExists(file) && Files.notExists(marker(file)),"refusing empty replacement");
        return new FabricLedger();
    }

    static FabricLedger get(ServerLevel level) {
        var server=level.getServer();
        return open(server.overworld().getDataStorage(),server.getWorldPath(LevelResource.ROOT).resolve("data"));
    }

    static FabricLedger open(net.minecraft.world.level.storage.DimensionDataStorage storage,Path data) {
        return storage.computeIfAbsent(new Factory<FabricLedger>(
                ()->fresh(data.resolve(NAME+".dat")),(root,provider)->checked(root,data.resolve(NAME+".dat")),
                net.minecraft.util.datafix.DataFixTypes.SAVED_DATA_COMMAND_STORAGE),NAME);
    }

    @Override public CompoundTag save(CompoundTag root,HolderLookup.Provider provider) {
        root.putInt("storage_schema",SCHEMA);
        root.putInt("minimum_reader",SCHEMA);
        root.putString("migration_state","complete");
        root.putString("last_writer",net.fabricmc.loader.api.FabricLoader.getInstance()
                .getModContainer(Bapp.ID).orElseThrow().getMetadata().getVersion().getFriendlyString());
        root.putUUID("world",world);
        root.put("roles",RoleLifecycle.history());
        root.put("identities",identities.copy());
        root.put("anchors",anchors.copy());
        root.put("quarantine",quarantine.copy());
        return root;
    }

    // Publish a complete snapshot before marking it clean. Never replace a foreign ledger.
    @Override public void save(File target,HolderLookup.Provider provider) {
        if(!isDirty()) return;
        Path file=target.toPath();
        try {
            var envelope=NbtUtils.addCurrentDataVersion(new CompoundTag());
            envelope.put("data",save(new CompoundTag(),provider));
            var temp=Files.createTempFile(file.getParent(),NAME,".tmp");
            try {
                NbtIo.writeCompressed(envelope,temp);
                if(Files.notExists(file) && Files.notExists(marker(file)))
                    Files.writeString(marker(file),world.toString(),StandardOpenOption.CREATE_NEW);
                else require(Files.isRegularFile(file) && world.equals(worldId(file)),"world changed");
                Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                setDirty(false);
            } finally { Files.deleteIfExists(temp); }
        } catch(IOException e) { throw new UncheckedIOException("Cannot save Fabric companion ledger",e); }
    }

    int size() { return identities.size(); }
    boolean contains(UUID id) { return identities.contains(id.toString()); }
    void register(UUID id,UUID owner,String role) {
        require(!contains(id) && RoleLifecycle.interactive(role),"duplicate or unknown registration");
        identities.put(id.toString(),CompanionIdentity.entry(owner,role));
        setDirty();
    }

    boolean matches(ItemStack stack) {
        var id=FabricPartners.id(stack);
        return id!=null && FabricPartners.numbered(stack)
                && CompanionIdentity.matches(identities.getCompound(id.toString()),
                        CompanionIdentity.read(stack,CompanionIdentity.HOLDER),FabricPartners.role(stack));
    }

    boolean placed(UUID id) { return anchors.contains(id.toString()); }

    private static String key(ServerLevel level,BlockPos pos) {
        return level.dimension().location()+"@"+pos.asLong();
    }

    UUID occupant(ServerLevel level,BlockPos pos) { return positions.get(key(level,pos)); }
    boolean at(UUID id,ServerLevel level,BlockPos pos) { return id.equals(occupant(level,pos)); }

    void place(ItemStack stack,ServerLevel level,BlockPos pos) {
        var id=FabricPartners.id(stack);
        require(matches(stack) && !placed(id) && occupant(level,pos)==null,"invalid placement");
        var location=new CompoundTag();
        location.putString("dimension",level.dimension().location().toString());
        location.putLong("pos",pos.asLong());
        anchors.put(id.toString(),location);
        positions.put(key(level,pos),id);
        setDirty();
    }

    void remove(UUID id,ServerLevel level,BlockPos pos) {
        if(id!=null && at(id,level,pos)) {
            anchors.remove(id.toString());
            positions.remove(key(level,pos));
            setDirty();
        }
    }

    void preserve(CompoundTag data,ServerLevel level,BlockPos pos) {
        var record=new CompoundTag();
        record.putString("dimension",level.dimension().location().toString());
        record.putLong("pos",pos.asLong());
        record.put("payload",data.copy());
        quarantine.put(UUID.randomUUID().toString(),record);
        setDirty();
    }
}
