package com.grash.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

// Not a FileMiniDTO subclass: MapStruct would then find two FileMapper methods for every FileMiniDTO field.
@Data
@NoArgsConstructor
public class FileThumbnailDTO {
    private Long id;
    private String name;
    private String url;
    private String thumbnailUrl;
}
