package com.android.diagnosis.model;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;


public class GeneralResponse {
    public GeneralResponse(TwoTuple<Boolean, String> result) {
        this.success = result.first;
        this.message = result.second;
    }

    public GeneralResponse(boolean success) {
        this.success = success;
    }

    public GeneralResponse(boolean success, String message) {
        this.success = success;
        this.message = message;
    }



    @JsonSerialize
    boolean success;

    @JsonSerialize
    String message;
}
