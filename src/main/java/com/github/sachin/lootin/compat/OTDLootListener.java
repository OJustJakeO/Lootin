package com.github.sachin.lootin.compat;

import com.github.sachin.lootin.Lootin;
import com.github.sachin.lootin.listeners.BaseListener;
import com.github.sachin.lootin.utils.ChestUtils;
import com.github.sachin.lootin.utils.ContainerType;
import com.github.sachin.lootin.utils.LConstants;
import org.bukkit.Location;
import org.bukkit.block.BlockState;
import org.bukkit.block.Barrel;
import org.bukkit.block.Chest;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.plugin.EventExecutor;

import java.lang.reflect.Method;

/**
 * Optional OhTheDungeonsYoullGo bridge. Uses reflective event registration so
 * Lootin can still build when the legacy OTD jar is not on the build classpath.
 */
public final class OTDLootListener extends BaseListener {

    public void register() {
        try {
            Class<?> raw = Class.forName("otd.api.event.ChestEvent");
            if (!Event.class.isAssignableFrom(raw)) {
                plugin.getLogger().warning("OTD ChestEvent is not a Bukkit Event; compatibility disabled.");
                return;
            }
            @SuppressWarnings("unchecked")
            Class<? extends Event> eventClass = (Class<? extends Event>) raw;
            EventExecutor executor = (listener, event) -> handle(event);
            plugin.getServer().getPluginManager().registerEvent(
                    eventClass, this, EventPriority.NORMAL, executor, plugin, true);
            plugin.getLogger().info("Registered OhTheDungeonsYoullGo loot compatibility.");
        } catch (ClassNotFoundException ex) {
            plugin.getLogger().warning("OhTheDungeonsYoullGo was detected but its ChestEvent API was not found.");
        } catch (Throwable ex) {
            plugin.getLogger().warning("Could not register OhTheDungeonsYoullGo compatibility: " + ex.getMessage());
        }
    }

    private void handle(Event event) {
        try {
            Location location = (Location) invoke(event, "getLocation");
            Object type = invoke(event, "getType");
            if (location == null || location.getWorld() == null || plugin.isBlackListWorld(location.getWorld())) return;
            if (type != null && plugin.getConfig()
                    .getStringList(LConstants.BLACK_LIST_OTD_STRUCTURES).contains(type.toString())) return;

            BlockState state = location.getBlock().getState();
            if (state instanceof Barrel) {
                ChestUtils.setLootinContainer(null, state, ContainerType.BARREL);
            } else if (state instanceof Chest) {
                ChestUtils.setLootinContainer(null, state, ContainerType.CHEST);
            }
        } catch (Throwable ex) {
            plugin.getLogger().warning("OTD loot event could not be processed: " + ex.getMessage());
        }
    }

    private Object invoke(Object target, String name) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(name);
        method.setAccessible(true);
        return method.invoke(target);
    }
}
