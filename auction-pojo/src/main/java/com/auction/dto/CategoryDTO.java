package com.auction.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

@Data
public class CategoryDTO implements Serializable {

    private Long id;

    @NotBlank(message = "分类名称不能为空")
    private String name;

    @NotNull(message = "排序值不能为空")
    private Integer sort;
}
