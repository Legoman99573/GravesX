package com.ranull.graves.inventory;

import com.ranull.graves.type.Grave;
import dev.cwhead.GravesX.proxy.NetworkGrave;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Represents a list of graves that can be displayed in an inventory.
 * Implements InventoryHolder to manage inventory display.
 */
public class GraveList implements InventoryHolder {
    private final UUID uuid;
    private volatile List<Grave> graveList;
    private final List<NetworkGrave> networkGraveList;
    private Inventory inventory;

    /**
     * Constructs a new GraveList instance with the given UUID and list of graves.
     *
     * @param uuid       The UUID associated with this GraveList.
     * @param graveList  The list of graves to be managed.
     */
    public GraveList(UUID uuid, List<Grave> graveList) {
        this(uuid, graveList, Collections.emptyList());
    }

    /**
     * Constructs a new GraveList that also shows graves on other servers of the proxy network.
     * Network graves are placed in the slots after the local graves.
     *
     * @param uuid             The UUID associated with this GraveList.
     * @param graveList        The local graves.
     * @param networkGraveList The graves on other servers.
     */
    public GraveList(UUID uuid, List<Grave> graveList, List<NetworkGrave> networkGraveList) {
        this.uuid = uuid;
        this.graveList = graveList;
        this.networkGraveList = List.copyOf(networkGraveList);
    }

    /**
     * Gets the local graves shown in this list.
     *
     * @return The local graves.
     */
    public List<Grave> getGraveList() {
        return graveList;
    }

    /**
     * Replaces the local graves, keeping slot lookups in line with a refreshed inventory.
     *
     * @param graveList The current local graves.
     */
    public void setGraveList(List<Grave> graveList) {
        this.graveList = graveList;
    }

    /**
     * Gets the graves on other servers shown after the local graves.
     *
     * @return The network graves (never null).
     */
    public List<NetworkGrave> getNetworkGraveList() {
        return networkGraveList;
    }

    /**
     * Gets the network grave at the specified slot, which comes after the local graves.
     *
     * @param slot The slot index.
     * @return The network grave at the slot, or null if the slot holds no network grave.
     */
    public NetworkGrave getNetworkGrave(int slot) {
        int index = slot - graveList.size();
        return index >= 0 && index < networkGraveList.size() ? networkGraveList.get(index) : null;
    }

    /**
     * Gets the inventory associated with this GraveList.
     *
     * @return The Inventory object.
     */
    @NotNull
    @Override
    public Inventory getInventory() {
        return inventory;
    }

    /**
     * Sets the inventory for this GraveList.
     *
     * @param inventory The Inventory object to set.
     */
    public void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    /**
     * Gets the UUID associated with this GraveList.
     *
     * @return The UUID.
     */
    public UUID getUUID() {
        return uuid;
    }

    /**
     * Gets the Grave object at the specified slot in the grave list.
     *
     * @param slot The slot index to retrieve the grave from.
     * @return The Grave object at the specified slot, or null if the slot is invalid.
     */
    public Grave getGrave(int slot) {
        return slot >= 0 && graveList.size() > slot ? graveList.get(slot) : null;
    }
}