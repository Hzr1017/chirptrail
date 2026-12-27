package com.chirptrail.common;

import java.util.List;

/** 统一分页结果：records 为当前页数据，total 为总记录数，pages 为总页数 */
public class PageResult<T> {
    private long total;
    private int pages;
    private int current;
    private int size;
    private List<T> records;

    public PageResult(long total, int current, int size, List<T> records) {
        this.total = total;
        this.current = current;
        this.size = size;
        this.records = records;
        this.pages = size <= 0 ? 0 : (int) ((total + size - 1) / size);
    }

    public static <T> PageResult<T> of(long total, int current, int size, List<T> records) {
        return new PageResult<>(total, current, size, records);
    }

    public long getTotal() { return total; }
    public int getPages() { return pages; }
    public int getCurrent() { return current; }
    public int getSize() { return size; }
    public List<T> getRecords() { return records; }
}
