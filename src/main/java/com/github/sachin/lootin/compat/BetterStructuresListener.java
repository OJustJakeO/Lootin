package com.github.sachin.lootin.compat;

import com.github.sachin.lootin.Lootin;
import com.github.sachin.lootin.listeners.BaseListener;
import com.github.sachin.lootin.utils.ChestUtils;
import com.github.sachin.lootin.utils.ContainerType;
import com.github.sachin.lootin.utils.LConstants;
import org.bukkit.Location;
import org.bukkit.block.Chest;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.persistence.PersistentDataType;

import java.lang.reflect.Method;
import java.util.Map;

/**
 * Optional BetterStructures bridge, loaded reflectively so the plugin does not
 * need BetterStructures/MagmaCore on its compile classpath.
 */
public final class BetterStructuresListener extends BaseListener {

    public void register() {
        registerEvent("com.magmaguy.betterstructures.api.ChestFillEvent", this::onChestFill);
        registerEvent("com.magmaguy.betterstructures.api.BuildPlaceEvent", this::onStructurePlace);
    }

    private void registerEvent(String className, java.util.function.Consumer<Event> handler) {
        try {
            Class<?> raw = Class.forName(className);
            if (!Event.class.isAssignableFrom(raw)) return;
            @SuppressWarnings("unchecked")
            Class<? extends Event> eventClass = (Class<? extends Event>) raw;
            EventExecutor executor = (listener, event) -> handler.accept(event);
            plugin.getServer().getPluginManager().registerEvent(
                    eventClass, this, EventPriority.NORMAL, executor, plugin, true);
        } catch (ClassNotFoundException ignored) {
            // Older/newer BetterStructures versions may not expose this event.
        } catch (Throwable ex) {
            plugin.getLogger().warning("Could not register BetterStructures event " + className + ": " + ex.getMessage());
        }
    }

    private void onChestFill(Event event) {
        try {
            Object rawContainer = invoke(event, "getContainer");
            if (rawContainer instanceof Chest chest) {
                ChestUtils.setLootinContainer(null, chest, ContainerType.CHEST);
            }
        } catch (Throwable ex) {
            plugin.getLogger().warning("BetterStructures chest-fill event failed: " + ex.getMessage());
        }
    }

    private void onStructurePlace(Event event) {
        try {
            Object fit = invoke(event, "getFitAnything");
            Object schematic = invoke(fit, "getSchematicContainer");
            Object fields = invoke(schematic, "getGeneratorConfigFields");
            if (invoke(fields, "getChestContents") == null) return;

            Object locations = invoke(schematic, "getChestLocations");
            Object base = invoke(fit, "getLocation");
            Object offset = invoke(fit, "getSchematicOffset");
            if (!(locations instanceof Iterable<?> iterable)) return;

            Class<?> projector = Class.forName("com.magmaguy.betterstructures.buildingfitter.util.LocationProjector");
            Method project = null;
            for (Method method : projector.getMethods()) {
                if (method.getName().equals("project") && method.getParameterCount() == 3) {
                    project = method;
                    break;
                }
            }
            if (project == null) return;
            Method finalProject = project;
            for (Object chestPosition : iterable) {
                Object result = finalProject.invoke(null, base, offset, chestPosition);
                if (!(result instanceof Location location)) continue;
                plugin.getScheduler().runTaskLater(plugin, () -> {
                    if (location.getBlock().getState() instanceof Chest chest) {
                        chest.getPersistentDataContainer().set(
                                LConstants.BETTER_STRUC_KEY, PersistentDataType.STRING, getGeneratorFileName(schematic));
                        chest.update(true, false);
                    }
                }, location, 1);
            }
        } catch (Throwable ex) {
            plugin.getLogger().warning("BetterStructures structure-place event failed: " + ex.getMessage());
        }
    }

    private String getGeneratorFileName(Object schematic) {
        try {
            Object fields = invoke(schematic, "getGeneratorConfigFields");
            Object name = invoke(fields, "getFilename");
            return name == null ? "" : name.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static void refillChest(Chest chest) {
        try {
            String fileName = chest.getPersistentDataContainer()
                    .get(LConstants.BETTER_STRUC_KEY, PersistentDataType.STRING);
            if (fileName == null || fileName.isEmpty()) return;
            Class<?> configClass = Class.forName("com.magmaguy.betterstructures.config.generators.GeneratorConfig");
            Object raw = invokeStatic(configClass, "getGeneratorConfigurations");
            if (!(raw instanceof Map<?, ?> configs)) return;
            Object fields = configs.get(fileName);
            if (fields == null) return;
            Object contents = invoke(fields, "getChestContents");
            if (contents != null) invoke(contents, "rollChestContents", chest);
        } catch (Throwable ex) {
            Lootin.getPlugin().getLogger().warning("Could not refill BetterStructures chest: " + ex.getMessage());
        }
    }

    private static Object invokeStatic(Class<?> type, String name, Object... args) throws ReflectiveOperationException {
        for (Method method : type.getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == args.length) {
                return method.invoke(null, args);
            }
        }
        throw new NoSuchMethodException(name);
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
