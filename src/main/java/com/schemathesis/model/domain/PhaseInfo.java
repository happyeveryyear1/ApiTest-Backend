package com.schemathesis.model.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PhaseInfo {
    private String name;
    private String status;
    private Double duration;
}
