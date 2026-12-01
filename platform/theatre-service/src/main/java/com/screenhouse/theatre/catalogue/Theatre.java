package com.screenhouse.theatre.catalogue;

import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "theatre")
public class Theatre {
    @Id
    private UUID theatreId;
    @Column(nullable = false, length = 180)
    private String name;
    @Column(nullable = false, length = 100)
    private String city;
    @Column(nullable = false, length = 300)
    private String address;
    @Column(nullable = false, length = 60)
    private String timezone;
    @Column(nullable = false, length = 20)
    private String status;
    protected Theatre() { }
    public UUID getTheatreId() { return theatreId; }
    public String getName() { return name; }
    public String getCity() { return city; }
    public String getAddress() { return address; }
    public String getTimezone() { return timezone; }
    public String getStatus() { return status; }
}
