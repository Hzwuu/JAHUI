package com.moontarot.common.api;

import com.baomidou.mybatisplus.core.metadata.IPage;
import java.util.List;

/**
 * 分页响应结构。
 *
 * @param total   总记录数
 * @param page    当前页码(1 起)
 * @param size    每页大小
 * @param records 当前页记录
 */
public record PageResult<T>(long total, long page, long size, List<T> records) {

    public static <T> PageResult<T> of(IPage<T> page) {
        return new PageResult<>(page.getTotal(), page.getCurrent(), page.getSize(), page.getRecords());
    }

    public static <T> PageResult<T> of(IPage<?> page, List<T> records) {
        return new PageResult<>(page.getTotal(), page.getCurrent(), page.getSize(), records);
    }
}
