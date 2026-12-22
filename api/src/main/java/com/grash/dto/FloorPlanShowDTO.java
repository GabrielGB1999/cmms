package com.grash.dto;

import lombok.Data;

@Data
public class FloorPlanShowDTO {
    private Long id;
    private String name;

    private FileThumbnailDTO image;

    private long area;

}
