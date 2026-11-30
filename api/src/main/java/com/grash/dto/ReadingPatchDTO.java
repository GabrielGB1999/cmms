package com.grash.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class ReadingPatchDTO {

    // No meter: a reading cannot be moved to another meter.
    private Double value;
}
