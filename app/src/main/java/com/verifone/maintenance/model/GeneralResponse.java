package com.verifone.maintenance.model;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.verifone.maintenance.utils.TwoTuple;

/**
 * General response model for API operations.
 * Contains success status and optional message.
 */
public class GeneralResponse {

    /**
     * Constructor from TwoTuple result
     * @param result Tuple containing success status and message
     */
    public GeneralResponse(TwoTuple<Boolean, String> result) {
        this.success = result.first;
        this.message = result.second;
    }

    /**
     * Constructor with only success status
     * @param success Whether the operation was successful
     */
    public GeneralResponse(boolean success) {
        this.success = success;
    }

    /**
     * Constructor with success status and message
     * @param success Whether the operation was successful
     * @param message Additional message describing the result
     */
    public GeneralResponse(boolean success, String message) {
        this.success = success;
        this.message = message;
    }

    /** Success status of the operation */
    @JsonSerialize
    boolean success;

    /** Optional message describing the operation result */
    @JsonSerialize
    String message;
}
