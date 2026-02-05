/*
 * Copyright (c) 2019. All Rights Reserved.
 * 最后修改：2019-07-09 18:00
 * 作者昵称：Shawn.XiaFei
 * 办公邮箱：shawn.xia@emdoor.com
 * 个人邮箱：Shawn.XiaFei@foxmail.com
 * 个人博客：https://www.jianshu.com/u/22310adb59a8
 * 任职单位：深圳市亿道控股有限公司
 * Copyright (c) Emdoor-Group.
 */

package com.verifone.maintenance.factory.abs;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;

import com.verifone.maintenance.utils.LogUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;


/**
 * ListView 通用适配器，支持子 View 重用
 */
public abstract class AbsLVAdapter<E, VH extends AbsLVAdapter.ViewHolder> extends BaseAdapter {

    private LayoutInflater inflater;
    private List<E> dataList;
    private int itemResId;

    public AbsLVAdapter(int itemResId) {
        this.itemResId = itemResId;
        this.dataList = new ArrayList<>();
    }

    @Override
    public int getCount() {
        return dataList.size();
    }

    @Override
    public E getItem(int position) {
        return dataList.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    public boolean add(E item) {
        return dataList.add(item);
    }

    public void add(int index, E item) {
        dataList.add(index, item);
    }

    public boolean addAll(Collection<E> list) {
        LogUtils.d("dataList add ");
        return dataList.addAll(list);
    }

    public boolean addAll(int index, Collection<E> list) {
        return dataList.addAll(index, list);
    }

    public List<E> getDataList() {
        return dataList;
    }

    public void clear() {
        dataList.clear();
    }

    /**
     * 子类不需要关注此处实现方式，禁止重写。
     */
    @Override
    public final View getView(int position, View convertView, ViewGroup parent) {
        if (null == inflater) {
            inflater = LayoutInflater.from(parent.getContext());
        }

        final VH holder;
        if (null == convertView) {
            convertView = inflater.inflate(itemResId, parent, false);
            holder = createViewHolder(convertView);
            convertView.setTag(holder);
        }
        else {
            holder = (VH) convertView.getTag();
        }
        bindViewHolder(position, holder);
        return convertView;
    }

    /**
     * 构建 ViewHolder 对象，直接 new 即可。
     */
    protected abstract VH createViewHolder(final View itemView);

    /**
     * 将数据与 ViewHolder 绑定
     */
    protected abstract void bindViewHolder(final int position, final VH holder);

    /**
     * 子类必须创建自己的 ViewHolder 并继承此类。
     */
    public static abstract class ViewHolder {
        public View itemView;

        public ViewHolder(View itemView) {
            this.itemView = itemView;
        }

        protected <T extends View> T $(int id) {
            return itemView.findViewById(id);
        }
    }
}
