package com.auction.enumeration;

import lombok.Getter;

@Getter
public enum SaleMode {
    FIXED_PRICE(1, "一口价直卖"),
    AUCTION(2, "限时竞价拍卖");

    private final int code;
    private final String desc;

    SaleMode(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static SaleMode fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (SaleMode mode : values()) {
            if (mode.code == code) {
                return mode;
            }
        }
        return null;
    }
}
