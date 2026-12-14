package com.denguewatch.model;

/**
 * Resident user who can browse the map, set a "My Area" block,
 * submit reports, and track their own report statuses.
 */
public class Resident extends User {

    private static final long serialVersionUID = 1L;

    private String myAreaBlockId;
    private String address;

    public Resident(String id, String name, String username, String password, String phone, String address) {
        super(id, name, username, password, phone);
        this.address = address == null ? "" : address.trim();
    }

    public String getMyAreaBlockId() {
        return myAreaBlockId;
    }

    public void setMyAreaBlockId(String myAreaBlockId) {
        this.myAreaBlockId = (myAreaBlockId == null || myAreaBlockId.isBlank())
                ? null
                : myAreaBlockId.trim();
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address == null ? "" : address.trim();
    }

    @Override
    public String getDashboardTitle() {
        return "Resident Portal - " + getName();
    }

    @Override
    public Role getRole() {
        return Role.RESIDENT;
    }
}
