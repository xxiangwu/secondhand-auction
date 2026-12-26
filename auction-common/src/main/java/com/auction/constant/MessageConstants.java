package com.auction.constant;

public final class MessageConstants {

    public static final String LOGIN_INVALID_EXPIRE = "登录凭证无效或已过期，请重新登录";

    public static final String AUDIT_REMARK_NOT_NULL ="审核未通过时，审核理由不能为空";

    public static final String FORCE_CLOSE_REASON_NOT_NULL = "强制下架理由不能为空";

    public static final String INVALID_AUCTION_DURATION_TIME ="竞拍商品缺少有效的竞拍时长";

    public static final String INVALID_SALE_MODE ="商品交易模式无效";

    public static final String INVALID_CATEGORY_ID ="商品分类ID无效";

    public static final String INVALID_CATEGORY_STATUS ="商品分类状态无效";

    public static final String USER_NOT_EXIST = "用户不存在";


    public static final String USER_ALREADY_EXISTS = "用户已存在";

    public static final String INVALID_USER_ID = "用户ID无效";

    public static final String INVALID_USER_STATUS = "用户状态无效";

    public static final String CANNOT_DISABLE_CURRENT_ADMIN = "不能禁用当前登录的管理员账号";

    public static final String PHONE_ALREADY_EXISTS = "该手机号已被其他账号使用";

    public static final String OLD_PASSWORD_ERROR = "原密码错误";

    public static final String RECHARGE_AMOUNT_INVALID = "充值金额必须大于0且最多保留两位小数";

    public static final String WALLET_ACCOUNT_NOT_EXIST = "钱包账户不存在";


    public static final String INVALID_TITLE = "商品标题错误";
    public static final String INVALID_COVER_IMAGE_URL = "商品封面图片错误";

    public static final String INVALID_FIXED_PRICE = "一口价价格错误";

    public static final String INVALID_STOCK = "库存错误";

     public static final String INVALID_START_AUCTION_PRICE = "起拍价格错误";
     public static final String INVALID_DEPOSIT_AMOUNT = "保证金错误";
     public static final String INVALID_BID_INCREMENT = "加价幅度错误";

     public static final String DEPOSIT_ALREADY_PAID = "您已缴纳过该商品的保证金";

     public static final String INVALID_BID_AMOUNT = "出价金额不合法（需大于0且最多两位小数）";

     public static final String CANNOT_BUY_OWN_ITEM = "不能购买自己发布的商品";

     public static final String ORDER_STATUS_NOT_ALLOW_PAY = "订单当前状态不允许支付";

     public static final String DEPOSIT_STATUS_INVALID = "保证金状态异常，无法抵扣";

     public static final String FROZEN_BALANCE_INSUFFICIENT = "冻结余额不足";

     public static final String ORDER_STATUS_NOT_ALLOW_CANCEL = "订单当前状态不允许取消";

     public static final String ALREADY_HAVE_PENDING_ORDER = "您已有该商品的待支付订单，请先完成支付或取消后再购买";



}
