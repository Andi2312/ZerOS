package org.zeroc.music.ui;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import org.zeroc.music.R;
import org.zeroc.music.model.Song;

import java.util.ArrayList;
import java.util.List;

/** Material bottom sheet with the current playback queue. */
public class QueueSheet extends BottomSheetDialogFragment {

    private static final String ARG_SONGS = "songs";
    private static final String ARG_INDEX = "index";
    private static final String ARG_PLAYING = "playing";

    public interface Callback {
        void onPick(int position);
    }

    private Callback callback;

    public static QueueSheet create(List<Song> songs, int index, boolean playing) {
        QueueSheet sheet = new QueueSheet();
        Bundle args = new Bundle();
        args.putParcelableArrayList(ARG_SONGS, new ArrayList<>(songs));
        args.putInt(ARG_INDEX, index);
        args.putBoolean(ARG_PLAYING, playing);
        sheet.setArguments(args);
        return sheet;
    }

    public void setCallback(Callback callback) {
        this.callback = callback;
    }

    public QueueSheet() {
        setStyle(STYLE_NORMAL, R.style.Zer_QueueSheet);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(d -> {
            BottomSheetDialog sheet = (BottomSheetDialog) d;
            FrameLayout container = sheet.findViewById(
                    com.google.android.material.R.id.design_bottom_sheet);
            if (container != null) {
                container.setBackgroundResource(android.R.color.transparent);
                BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(container);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(false);
            }
        });
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.sheet_queue, container, false);
        Bundle args = getArguments();
        if (args == null) return view;
        ArrayList<Song> songs = args.getParcelableArrayList(ARG_SONGS);
        int index = args.getInt(ARG_INDEX, -1);
        boolean playing = args.getBoolean(ARG_PLAYING, false);
        TextView title = view.findViewById(R.id.title);
        title.setText(getString(R.string.queue_count, songs == null ? 0 : songs.size()));

        RecyclerView list = view.findViewById(R.id.list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        int count = songs == null ? 0 : songs.size();
        float density = getResources().getDisplayMetrics().density;
        int rowHeight = Math.round(64 * density);
        int maxHeight = Math.round(getResources().getDisplayMetrics().heightPixels * 0.55f);
        list.getLayoutParams().height = Math.min(Math.max(1, count) * rowHeight, maxHeight);
        QueueAdapter adapter = new QueueAdapter();
        adapter.setItems(songs == null ? new ArrayList<>() : songs, index, playing);
        adapter.setListener(position -> {
            if (callback != null) callback.onPick(position);
            dismissAllowingStateLoss();
        });
        list.setAdapter(adapter);
        return view;
    }
}
