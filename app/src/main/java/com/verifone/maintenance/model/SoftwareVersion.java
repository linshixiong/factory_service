package com.verifone.maintenance.model;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;

/**
 * Software version information model.
 * Contains details about installed software components.
 */
@JsonSerialize
public class SoftwareVersion {
    /** Component name */
    @JsonSerialize
    String name;

    /** Component type (e.g., application, system, library) */
    @JsonSerialize
    String type;

    /** Version string */
    @JsonSerialize
    String version;

    /** Package name (optional, only included if not null) */
    @JsonSerialize(include = JsonSerialize.Inclusion.NON_NULL)
    String packageName;
}
