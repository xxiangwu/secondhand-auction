package com.auction.enumeration;

import lombok.Getter;

@Getter
public enum ResultCode {

    SUCCESS(200, "操作成功"),
    BAD_REQUEST(400, "请求参数不合法"),
    UNAUTHORIZED(401, "未登录或登录已过期"),
    FORBIDDEN(403, "无权限执行该操作"),
    NOT_FOUND(404, "目标资源不存在"),
    CONFLICT(409, "并发冲突或重复提交，请重试"),
    INTERNAL_ERROR(500, "系统内部异常"),

    // 用户与认证业务错误码（1000+）
    USER_ALREADY_EXISTS(1001, "用户名或手机号已存在"),
    INVALID_CREDENTIALS(1002, "用户名或密码错误"),
    USER_DISABLED(1003, "账号已被禁用"),

    // 钱包与账务业务错误码（2000+）
    WALLET_INSUFFICIENT_BALANCE(2001, "钱包可用余额不足"),
    WALLET_CONCURRENT_CONFLICT(2002, "资金变动并发冲突，请稍后重试"),
    DUPLICATE_LEDGER_OPERATION(2003, "重复的资金操作请求"),

    // 商品与分类业务错误码（3000+）
    ITEM_NOT_FOUND(3001, "商品不存在"),
    ITEM_STATUS_INVALID(3002, "商品当前状态不允许该操作"),
    ITEM_OUT_OF_STOCK(3003, "商品已售罄"),
    CATEGORY_NOT_FOUND(3004, "商品分类不存在"),
    CATEGORY_HAS_ITEMS(3005, "该分类下仍有关联商品，不可删除"),
    CATEGORY_ALREADY_EXISTS(3006, "商品分类名称已存在"),

    // 竞拍业务错误码（4000+）
    AUCTION_NOT_ACTIVE(4001, "竞拍尚未开始或已结束"),
    AUCTION_DEPOSIT_REQUIRED(4002, "请先缴纳竞拍保证金后再出价"),
    AUCTION_BID_TOO_LOW(4003, "出价必须不低于起拍价且满足最小加价幅度"),
    AUCTION_BID_CONFLICT(4004, "当前出价已被其他用户超越，请刷新后重试"),
    AUCTION_SELF_BID_FORBIDDEN(4005, "卖家不可参与自己商品的竞拍"),

    // 订单业务错误码（5000+）
    ORDER_NOT_FOUND(5001, "订单不存在"),
    ORDER_STATUS_INVALID(5002, "订单当前状态不允许该流转"),
    ORDER_EXPIRED(5003, "订单已超过支付时限");

    private final int code;
    private final String message;

    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
