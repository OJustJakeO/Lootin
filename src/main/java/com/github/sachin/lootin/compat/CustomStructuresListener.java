package com.github.sachin.lootin.compat;

import com.github.sachin.lootin.listeners.BaseListener;
import com.github.sachin.lootin.utils.ChestUtils;
import com.github.sachin.lootin.utils.ContainerType;
import com.github.sachin.lootin.utils.LConstants;
import org.bukkit.Location;
import org.bukkit.block.Barrel;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Container;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.persistence.PersistentDataType;

import java.lang.reflect.Method;
import java.util.Random;

/**
 * Optional CustomStructures bridge. Reflection keeps Lootin buildable without
 * requiring a particular CustomStructures jar at compile time.
 */
public final class CustomStructuresListener extends BaseListener {

    public void register() {
        try {
            Class<?> raw = Class.forName("com.ryandw11.structure.api.LootPopulateEvent");
            if (!Event.class.isAssignableFrom(raw)) {
                plugin.getLogger().warning("CustomStructures LootPopulateEvent is not a Bukkit Event.");
                return;
            }
            @SuppressWarnings("unchecked")
            Class<? extends Event> eventClass = (Class<? extends Event>) raw;
            EventExecutor executor = (listener, event) -> handle(event);
            plugin.getServer().getPluginManager().registerEvent(
                    eventClass, this, EventPriority.NORMAL, executor, plugin, true);
            plugin.getLogger().info("Registered CustomStructures loot compatibility.");
        } catch (ClassNotFoundException ex) {
            plugin.getLogger().warning("CustomStructures was detected but its loot event API was not found.");
        } catch (Throwable ex) {
            plugin.getLogger().warning("Could not register CustomStructures compatibility: " + ex.getMessage());
        }
    }

    private void handle(Event event) {
        try {
            Location location = (Location) invoke(event, "getLocation");
            Object structure = invoke(event, "getStructure");
            Object rawName = structure == null ? null : invoke(structure, "getName");
            String structureName = rawName == null ? null : rawName.toString();
            if (location == null || location.getWorld() == null || structureName == null
                    || plugin.isBlackListWorld(location.getWorld())
                    || plugin.getConfig().getStringList(LConstants.BLACK_LIST_CUSTOM_STRUCTURES).contains(structureName)) {
                return;
            }

            BlockState state = location.getBlock().getState();
            if (state instanceof Chest chest) {
                ChestUtils.setLootinContainer(null, state, ContainerType.CHEST);
                chest.getPersistentDataContainer().set(LConstants.CUSTOM_STRUC_KEY, PersistentDataType.STRING, structureName);
                chest.update(true, false);
            } else if (state instanceof Barrel barrel) {
                ChestUtils.setLootinContainer(null, state, ContainerType.BARREL);
                barrel.getPersistentDataContainer().set(LConstants.CUSTOM_STRUC_KEY, PersistentDataType.STRING, structureName);
                barrel.update(true, false);
            }
        } catch (Throwable ex) {
            plugin.getLogger().warning("CustomStructures loot event could not be processed: " + ex.getMessage());
        }
    }

    /** Returns the selected vanilla loot-table key, or null for custom loot. */
    public static String getMinecraftLootTableKey(Container container) {
        try {
            Object table = nextLootTable(container);
            if (table == null || !table.getClass().getSimpleName().equals("MinecraftLootTable")) return null;
            Object name = invoke(table, "getName");
            return name == null ? null : name.toString();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Fills the container snapshot from a selected CustomStructures loot table. */
    public static boolean refillCustomContainer(Container container) {
        try {
            Object table = nextLootTable(container);
            if (table == null || table.getClass().getSimpleName().equals("MinecraftLootTable")) return false;
            Class<?> replacer = Class.forName("com.ryandw11.structure.schematic.LootTableReplacer");
            for (Method method : replacer.getMethods()) {
                if (method.getName().equals("replaceChestContent") && method.getParameterCount() == 3) {
                    method.invoke(null, table, new Random(), container.getSnapshotInventory());
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static Object nextLootTable(Container container) throws ReflectiveOperationException {
        String structureName = container.getPersistentDataContainer()
                .get(LConstants.CUSTOM_STRUC_KEY, PersistentDataType.STRING);
        if (structureName == null) return null;

        Class<?> customStructures = Class.forName("com.ryandw11.structure.CustomStructures");
        Object instance = customStructures.getMethod("getInstance").invoke(null);
        Object handler = invoke(instance, "getStructureHandler");
        Object structure = handler == null ? null : invoke(handler, "getStructure", structureName);
        if (structure == null) return null;

        Class<?> tableTypeClass = Class.forName("com.ryandw11.structure.loottables.LootTableType");
        @SuppressWarnings({"unchecked", "rawtypes"})
        Object tableType = Enum.valueOf((Class<? extends Enum>) tableTypeClass.asSubclass(Enum.class),
                container instanceof Chest ? "CHEST" : "BARREL");
        Object collection = invoke(structure, "getLootTables", tableType);
        return collection == null ? null : invoke(collection, "next");
    }

    private static Object invoke(Object target, String name, Object... args) throws ReflectiveOperationException {
        if (target == null) return null;
        for (Method method : target.getClass().getMethods()) {
            if (!method.getName().equals(name) || method.getParameterCount() != args.length) continue;
            try {
                method.setAccessible(true);
                return method.invoke(target, args);
            } catch (IllegalArgumentException ignored) {
            }
        }
        throw new NoSuchMethodException(name);
    }
}
