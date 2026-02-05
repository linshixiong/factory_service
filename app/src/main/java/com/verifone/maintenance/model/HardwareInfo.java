package com.verifone.maintenance.model;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;

/**
 * Hardware information model.
 * Contains device hardware details including model, serial numbers, and network addresses.
 */
@JsonSerialize
public class HardwareInfo {
    /** Device model name */
    @JsonSerialize
    String model;

    /** Part number */
    @JsonSerialize
    String pn;

    /** Hardware revision */
    @JsonSerialize
    String rev;

    /** Lot number */
    @JsonSerialize
    String lot;

    /** Serial number */
    @JsonSerialize
    String sn;

    /** Bluetooth MAC address */
    @JsonSerialize
    String btmacaddr;

    /** Wi-Fi MAC address */
    @JsonSerialize
    String wifimacaddr;

    /** Ethernet MAC address */
    @JsonSerialize
    String ethmacaddr;

    /** IPv4 address */
    @JsonSerialize
    String ipaddr;

    /** IPv6 address */
    @JsonSerialize
    String ipaddr_v6;
}
