package com.android.diagnosis.model;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;

@JsonSerialize
public class HardwareInfo {
    @JsonSerialize
    String model;
    @JsonSerialize
    String pn;
    @JsonSerialize
    String rev;
    @JsonSerialize
    String lot;
    @JsonSerialize
    String sn;
    @JsonSerialize
    String btmacaddr;
    @JsonSerialize
    String wifimacaddr;
    @JsonSerialize
    String ethmacaddr;
    @JsonSerialize
    String ipaddr;
    @JsonSerialize
    String ipaddr_v6;
}
