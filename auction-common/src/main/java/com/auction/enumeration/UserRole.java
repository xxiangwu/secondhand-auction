package com.auction.enumeration;

public enum UserRole {
    /** 普通用户（用户端：既是买家也是卖家，可发布商品、购买、参拍） */
    USER,
    /** 平台管理员（管理端：负责商品审核、分类管理、账号管理、订单监管与审计） */
    ADMIN
}
