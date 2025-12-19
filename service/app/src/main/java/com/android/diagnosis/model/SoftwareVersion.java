package com.android.diagnosis.model;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;

@JsonSerialize
public class SoftwareVersion {
    @JsonSerialize
    String name;
    @JsonSerialize
    String type;
    @JsonSerialize
    String version;

    @JsonSerialize(include = JsonSerialize.Inclusion.NON_NULL)
    String packageName;
}
