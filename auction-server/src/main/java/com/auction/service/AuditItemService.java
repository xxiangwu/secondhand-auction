package com.auction.service;

import com.auction.dto.AdminItemPageQueryDTO;
import com.auction.dto.AuditDTO;
import com.auction.dto.ForceCloseDTO;
import com.auction.result.PageResult;
import com.auction.vo.AdminItemVO;

public interface AuditItemService {
    PageResult<AdminItemVO> page(AdminItemPageQueryDTO adminItemPageQueryDTO);

    AdminItemVO getAuditItem(Long id);

    void audit(Long id, AuditDTO auditDTO);

    void forceClose(Long id, ForceCloseDTO forceCloseDTO);
}
