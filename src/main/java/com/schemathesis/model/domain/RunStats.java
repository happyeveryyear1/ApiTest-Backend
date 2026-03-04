package com.schemathesis.model.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RunStats {
    private int total;
    private int passed;
    private int failed;
    private int error;
    private int skipped;
}
