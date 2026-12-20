package com.auction.service;

import com.auction.dto.ItemPageQueryDTO;
import com.auction.dto.UserItemDTO;
import com.auction.dto.UserItemEditDTO;
import com.auction.dto.UserItemPageQueryDTO;
import com.auction.result.PageResult;
import com.auction.vo.ItemPageQueryVO;
import com.auction.vo.UserItemPageQueryVO;

public interface UserItemService {
    Long save(UserItemDTO userItemDTO);

    PageResult<ItemPageQueryVO> page(ItemPageQueryDTO itemPageQueryDTO);

    ItemPageQueryVO getById(Long id);

    void Resave(UserItemEditDTO userItemEditDTO);

    void close(Long id);

    PageResult<UserItemPageQueryVO> myPage(UserItemPageQueryDTO userItemPageQueryDTO);
}
