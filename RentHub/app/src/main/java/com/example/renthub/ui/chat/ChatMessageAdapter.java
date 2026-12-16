package com.example.renthub.ui.chat;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ChatMessageAdapter
        extends RecyclerView.Adapter<ChatMessageAdapter.Holder> {

    private final String currentUid;
    private final List<DocumentSnapshot> items = new ArrayList<>();

    private final SimpleDateFormat timeFormat =
            new SimpleDateFormat("HH:mm", new Locale("vi", "VN"));

    public ChatMessageAdapter(String currentUid) {
        this.currentUid = currentUid;
    }

    public void submit(List<DocumentSnapshot> documents) {
        items.clear();
        items.addAll(documents);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        FrameLayout root = new FrameLayout(parent.getContext());
        root.setLayoutParams(new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        root.setPadding(dp(parent, 4), dp(parent, 5),
                dp(parent, 4), dp(parent, 5));

        LinearLayout bubble = new LinearLayout(parent.getContext());
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setPadding(dp(parent, 14), dp(parent, 10),
                dp(parent, 14), dp(parent, 8));

        TextView content = new TextView(parent.getContext());
        content.setTextSize(15);
        content.setTextColor(Color.parseColor("#14344B"));

        int maxWidth = (int) (
                parent.getResources().getDisplayMetrics().widthPixels * 0.72f
        );
        content.setMaxWidth(maxWidth);

        TextView status = new TextView(parent.getContext());
        status.setTextSize(10);
        status.setTextColor(Color.parseColor("#718096"));
        status.setGravity(Gravity.END);
        status.setPadding(0, dp(parent, 6), 0, 0);

        bubble.addView(content);
        bubble.addView(status);
        root.addView(bubble);

        return new Holder(root, bubble, content, status);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        DocumentSnapshot document = items.get(position);
        boolean mine = currentUid.equals(document.getString("senderId"));

        holder.content.setText(document.getString("text"));

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.gravity = mine ? Gravity.END : Gravity.START;
        holder.bubble.setLayoutParams(params);

        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.parseColor(mine ? "#E3F5ED" : "#FFFFFF"));
        background.setCornerRadius(dp(holder.bubble, 16));
        holder.bubble.setBackground(background);

        Timestamp timestamp = document.getTimestamp("createdAt");
        String time = timestamp == null
                ? ""
                : timeFormat.format(timestamp.toDate());

        if (mine) {
            String state;

            if (document.getMetadata().hasPendingWrites()) {
                state = "Đang gửi";
            } else if (Boolean.TRUE.equals(document.getBoolean("read"))) {
                state = "Đã đọc";
            } else {
                state = "Đã gửi";
            }

            holder.status.setText(time.isEmpty() ? state : time + " · " + state);
        } else {
            holder.status.setText(time);
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    private static int dp(android.view.View view, int value) {
        return Math.round(
                value * view.getResources().getDisplayMetrics().density
        );
    }

    static class Holder extends RecyclerView.ViewHolder {
        final LinearLayout bubble;
        final TextView content;
        final TextView status;

        Holder(
                FrameLayout root,
                LinearLayout bubble,
                TextView content,
                TextView status
        ) {
            super(root);
            this.bubble = bubble;
            this.content = content;
            this.status = status;
        }
    }
}