package com.verifone.maintenance.factory.testcase;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import com.verifone.maintenance.factory.abs.AbsFragment;
import com.verifone.maintenance.utils.FileUtils;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;


public class BordIdFgmt extends AbsFragment {

    @Override
    protected void setTestItemInfo() {
        super.key = "bord_id";
        super.title = "Bord Id";
    }

    @Override
    protected void inflateChildView(LayoutInflater inflater, ViewGroup container) {

    }

    @Override
    protected void onChildViewCreated(View view, Bundle savedInstanceState) {
        setButtonEnabled(true, true);
        run();
    }


    public int run() {

        String boardIdStr = null;
        try {
            boardIdStr = FileUtils.readAllString("/sys/class/misc/boardid/version_boardid");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        String[] boardIds = boardIdStr.split("\n");

        List<String> idList = Arrays.asList(boardIds);

        String board1_id_uv = "";
        String board4_id_uv = "";
        String board_id2 = "";
        String board_id3 = "";
        String board_id5 = "";
        String board_id6 = "";

        int gpio3 = 0;
        int gpio4 = 0;

        for (String id : idList) {
            if (id.contains("board1_id_uv")) {
                board1_id_uv = id;
            }
            if (id.contains("board4_id_uv")) {
                board4_id_uv = id;

            }
            if (id.contains("board_id2")) {
                board_id2 = id;
            }
            if (id.contains("board_id3")) {
                board_id3 = id;
            }
            if (id.contains("board_id5")) {
                board_id5 = id;
            }
            if (id.contains("board_id6")) {
                board_id6 = id;
            }
        }
        StringBuffer sb = new StringBuffer();

        sb.append(board1_id_uv).append("\n")
                .append(board4_id_uv);

        if (TextUtils.isEmpty(sb.toString().trim())) {
            autoPerformClick(false, 1000);
        } else {
            autoPerformClick(true, 1000);
        }


        return 0;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
    }
}
