package com.example.renthub.ui.chat;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.renthub.R;
import com.example.renthub.ui.room.Room;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ChatActivity extends AppCompatActivity {

    private final ChatRepository repository = new ChatRepository();
    private final List<Room> rooms = new ArrayList<>();
    private final Set<String> attemptedReads = new HashSet<>();

    private Spinner spinner;
    private RecyclerView recycler;
    private TextView subtitle;
    private TextView empty;
    private TextInputEditText input;
    private MaterialButton sendButton;

    private ChatMessageAdapter adapter;
    private ListenerRegistration roomsListener;
    private ListenerRegistration messagesListener;

    private QuerySnapshot latestSnapshot;
    private Room selectedRoom;
    private String selectedRoomId = "";
    private String conversationKey = "";
    private String uid;

    private boolean started;
    private boolean resumed;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_chat);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        uid = user.getUid();

        if (state != null) {
            selectedRoomId = state.getString("selectedRoomId", "");
        }

        spinner = findViewById(R.id.spinnerChatRoom);
        recycler = findViewById(R.id.rvChatMessages);
        subtitle = findViewById(R.id.tvChatSubtitle);
        empty = findViewById(R.id.tvChatEmpty);
        input = findViewById(R.id.edtChatMessage);
        sendButton = findViewById(R.id.btnChatSend);

        findViewById(R.id.btnChatBack).setOnClickListener(v -> finish());

        adapter = new ChatMessageAdapter(uid);
        LinearLayoutManager manager = new LinearLayoutManager(this);
        manager.setStackFromEnd(true);
        recycler.setLayoutManager(manager);
        recycler.setAdapter(adapter);

        sendButton.setEnabled(false);
        sendButton.setOnClickListener(v -> sendMessage());

        spinner.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id
                    ) {
                        if (started && position < rooms.size()) {
                            openRoom(rooms.get(position));
                        }
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> parent) {
                    }
                }
        );
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (uid == null) return;

        started = true;

        repository.getProfile(uid).addOnCompleteListener(this, task -> {
            if (!started) return;

            if (!task.isSuccessful() || task.getResult() == null
                    || !task.getResult().exists()) {
                showError("Không tải được hồ sơ để mở tin nhắn");
                return;
            }

            String role = task.getResult().getString("role");
            boolean landlord = "LANDLORD".equalsIgnoreCase(role);

            if (!landlord && !"TENANT".equalsIgnoreCase(role)) {
                showError("Vai trò tài khoản chưa hợp lệ");
                return;
            }

            if (roomsListener != null) roomsListener.remove();

            roomsListener = repository.watchRooms(
                    uid,
                    landlord,
                    (snapshot, error) -> {
                        if (!started) return;

                        if (error != null) {
                            android.util.Log.e("RentHubChat",
                                    "Lỗi tải phòng chat", error);
                            showError(error.getLocalizedMessage());
                            return;
                        }

                        if (snapshot != null) {
                            displayRooms(snapshot, landlord);
                        }
                    }
            );
        });
    }

    private void displayRooms(QuerySnapshot snapshot, boolean landlord) {
        rooms.clear();
        List<String> labels = new ArrayList<>();

        for (DocumentSnapshot document : snapshot.getDocuments()) {
            Room room = document.toObject(Room.class);
            if (room == null) continue;

            room.setId(document.getId());

            if (isBlank(room.getLandlordId())
                    || isBlank(room.getTenantId())
                    || room.getLandlordId().equals(room.getTenantId())) {
                continue;
            }

            rooms.add(room);

            String otherName = landlord
                    ? room.getTenantName()
                    : room.getLandlordName();

            labels.add(
                    safe(room.getName(), "Phòng trọ")
                            + " — "
                            + safe(otherName, landlord ? "Người thuê" : "Chủ trọ")
            );
        }

        spinner.setAdapter(new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_dropdown_item,
                labels
        ));

        if (rooms.isEmpty()) {
            stopMessages();
            selectedRoom = null;
            sendButton.setEnabled(false);
            adapter.submit(new ArrayList<>());
            empty.setText("Chưa có phòng liên kết để trò chuyện");
            empty.setVisibility(View.VISIBLE);
            subtitle.setText("Tin nhắn giữa chủ trọ và người thuê");
            return;
        }

        int selection = 0;
        for (int i = 0; i < rooms.size(); i++) {
            if (rooms.get(i).getId().equals(selectedRoomId)) {
                selection = i;
                break;
            }
        }

        spinner.setSelection(selection);
        openRoom(rooms.get(selection));
    }

    private void openRoom(Room room) {
        String key = room.getId() + "|"
                + room.getLandlordId() + "|" + room.getTenantId();

        if (key.equals(conversationKey) && messagesListener != null) return;

        stopMessages();

        selectedRoom = room;
        selectedRoomId = room.getId();
        conversationKey = key;

        boolean landlord = uid.equals(room.getLandlordId());
        String otherName = landlord
                ? room.getTenantName()
                : room.getLandlordName();

        subtitle.setText(
                safe(otherName, landlord ? "Người thuê" : "Chủ trọ")
                        + " · " + safe(room.getName(), "Phòng trọ")
        );

        sendButton.setEnabled(true);
        empty.setText("Đang tải tin nhắn...");
        empty.setVisibility(View.VISIBLE);
        adapter.submit(new ArrayList<>());

        final String expectedKey = key;

        messagesListener = repository.watchMessages(room, (snapshot, error) -> {
            if (!started || !expectedKey.equals(conversationKey)) return;

            if (error != null) {
                android.util.Log.e("RentHubChat", "Lỗi tải tin nhắn", error);
                showError(error.getLocalizedMessage());
                return;
            }

            if (snapshot == null) return;

            latestSnapshot = snapshot;
            adapter.submit(snapshot.getDocuments());

            empty.setText("Chưa có tin nhắn. Hãy bắt đầu trò chuyện!");
            empty.setVisibility(snapshot.isEmpty() ? View.VISIBLE : View.GONE);

            if (!snapshot.isEmpty()) {
                recycler.scrollToPosition(adapter.getItemCount() - 1);
            }

            markVisibleConversationRead();
        });
    }

    private void sendMessage() {
        if (selectedRoom == null || input.getText() == null) return;

        String text = input.getText().toString().trim();
        if (text.isEmpty()) return;

        if (text.length() > 2000) {
            showError("Tin nhắn tối đa 2000 ký tự");
            return;
        }

        Room room = selectedRoom;
        input.setText("");

        repository.send(room, uid, text).addOnFailureListener(error -> {
            android.util.Log.e("RentHubChat", "Lỗi gửi tin nhắn", error);

            if (!started) return;

            if (selectedRoom != null
                    && selectedRoom.getId().equals(room.getId())
                    && input.getText() != null
                    && input.getText().length() == 0) {
                input.setText(text);
            }

            showError("Không gửi được tin nhắn. Kiểm tra mạng và quyền Firestore.");
        });
    }

    private void markVisibleConversationRead() {
        if (!resumed || !hasWindowFocus() || latestSnapshot == null) return;

        List<DocumentSnapshot> unread = new ArrayList<>();

        for (DocumentSnapshot document : latestSnapshot.getDocuments()) {
            boolean received = uid.equals(document.getString("receiverId"));
            boolean read = Boolean.TRUE.equals(document.getBoolean("read"));

            if (received && !read
                    && !document.getMetadata().hasPendingWrites()
                    && attemptedReads.add(document.getId())) {
                unread.add(document);
            }
        }

        if (unread.isEmpty()) return;

        // Giữ danh sách đã thử để tránh lặp ghi liên tục nếu rules từ chối.
        repository.markRead(unread).addOnFailureListener(error -> {
            android.util.Log.e("RentHubChat", "Lỗi cập nhật đã đọc", error);

            if (started) {
                showError("Chưa cập nhật được trạng thái đọc. Mở lại cuộc chat để thử lại.");
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        markVisibleConversationRead();
    }

    @Override
    protected void onPause() {
        resumed = false;
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) markVisibleConversationRead();
    }

    @Override
    protected void onStop() {
        started = false;

        if (roomsListener != null) {
            roomsListener.remove();
            roomsListener = null;
        }

        stopMessages();
        super.onStop();
    }

    private void stopMessages() {
        if (messagesListener != null) {
            messagesListener.remove();
            messagesListener = null;
        }

        conversationKey = "";
        latestSnapshot = null;
        attemptedReads.clear();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putString("selectedRoomId", selectedRoomId);
        super.onSaveInstanceState(state);
    }

    private void showError(String message) {
        Toast.makeText(
                this,
                message == null ? "Có lỗi khi tải tin nhắn" : message,
                Toast.LENGTH_LONG
        ).show();
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private static String safe(String value, String fallback) {
        return isBlank(value) ? fallback : value;
    }
}