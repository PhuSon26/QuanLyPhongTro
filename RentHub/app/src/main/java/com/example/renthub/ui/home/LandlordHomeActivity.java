package com.example.renthub.ui.home;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.renthub.R;
import com.example.renthub.ui.chat.ChatActivity;
import com.example.renthub.ui.chat.ChatRepository;
import com.example.renthub.ui.invoice.InvoiceListActivity;
import com.example.renthub.ui.room.LandlordRequestAdapter;
import com.example.renthub.ui.room.LandlordRoomListActivity;
import com.example.renthub.ui.room.RentalRequest;
import com.example.renthub.ui.room.Room;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class LandlordHomeActivity extends AppCompatActivity {
    private final ChatRepository chatRepository = new ChatRepository();
    private ListenerRegistration unreadChatListener;
    private View badgeHomeChatDot;
    private TextView tvGreeting;
    private MaterialButton btnHomeViewRooms;
    private ImageButton btnHomeNotification;
    private View badgeHomeNotificationDot;

    // THỐNG KÊ
    private TextView tvStat1, tvStat2, tvStat3, tvStat4;

    // YÊU CẦU THUÊ PHÒNG CHỜ DUYỆT
    private View layoutLandlordRequestsSection;
    private TextView tvLandlordRequestsTitle;
    private RecyclerView rvLandlordRequests;
    private LandlordRequestAdapter landlordRequestAdapter;
    private final List<RentalRequest> pendingRequestList = new ArrayList<>();

    // PHÒNG GẦN ĐÂY
    private View cardRecentRoom1, cardRecentRoom2;
    private TextView tvRecentRoom1, tvRecentRoomDesc1, tvRecentStatus1;
    private TextView tvRecentRoom2, tvRecentRoomDesc2, tvRecentStatus2;

    private FirebaseFirestore db;
    private FirebaseAuth mAuth;
    private ListenerRegistration notificationListener;
    private boolean isFirstNotifLoad = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        db = FirebaseFirestore.getInstance();
        mAuth = FirebaseAuth.getInstance();

        initViews();
        displayGreeting();
        setupListeners();
        requestNotificationPermission();
    }

    private void requestNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                androidx.core.app.ActivityCompat.requestPermissions(this, new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadDashboardData();
        listenToLandlordNotifications();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (notificationListener != null) {
            notificationListener.remove();
        }
    }

    private void listenToLandlordNotifications() {
        if (mAuth.getCurrentUser() == null) return;
        String uid = mAuth.getCurrentUser().getUid();

        if (notificationListener != null) {
            notificationListener.remove();
        }

        notificationListener = db.collection("notifications")
                .whereEqualTo("receiverId", uid)
                .addSnapshotListener((snapshots, e) -> {
                    if (e != null || snapshots == null) return;

                    int unreadCount = 0;
                    for (DocumentSnapshot doc : snapshots.getDocuments()) {
                        Boolean read = doc.getBoolean("read");
                        if (read == null || !read) {
                            unreadCount++;
                        }
                    }

                    if (badgeHomeNotificationDot != null) {
                        badgeHomeNotificationDot.setVisibility(unreadCount > 0 ? View.VISIBLE : View.GONE);
                    }
                    if (btnHomeNotification != null) {
                        btnHomeNotification.setColorFilter(unreadCount > 0 ? Color.parseColor("#E53935") : Color.parseColor("#14344B"));
                    }

                    if (!isFirstNotifLoad) {
                        for (com.google.firebase.firestore.DocumentChange dc : snapshots.getDocumentChanges()) {
                            if (dc.getType() == com.google.firebase.firestore.DocumentChange.Type.ADDED) {
                                try {
                                    com.example.renthub.ui.notification.NotificationModel notif = dc.getDocument().toObject(com.example.renthub.ui.notification.NotificationModel.class);
                                    if (notif != null && !notif.isRead()) {
                                        Toast.makeText(LandlordHomeActivity.this, "🔔 " + notif.getTitle() + "\n" + notif.getBody(), Toast.LENGTH_LONG).show();
                                    }
                                } catch (Exception ex) {
                                    android.util.Log.e("LandlordHome", "Lỗi nạp thông báo", ex);
                                }
                            }
                        }
                    }
                    isFirstNotifLoad = false;
                });
    }

    private void initViews() {
        tvGreeting = findViewById(R.id.tvGreeting);
        btnHomeViewRooms = findViewById(R.id.btnHomeViewRooms);
        btnHomeNotification = findViewById(R.id.btnHomeNotification);
        badgeHomeNotificationDot = findViewById(R.id.badgeHomeNotificationDot);

        tvStat1 = findViewById(R.id.tvStat1);
        tvStat2 = findViewById(R.id.tvStat2);
        tvStat3 = findViewById(R.id.tvStat3);
        tvStat4 = findViewById(R.id.tvStat4);

        // Ánh xạ khu vực yêu cầu thuê phòng cần duyệt
        layoutLandlordRequestsSection = findViewById(R.id.layoutLandlordRequestsSection);
        tvLandlordRequestsTitle = findViewById(R.id.tvLandlordRequestsTitle);
        rvLandlordRequests = findViewById(R.id.rvLandlordRequests);

        if (rvLandlordRequests != null) {
            rvLandlordRequests.setLayoutManager(new LinearLayoutManager(this));
            landlordRequestAdapter = new LandlordRequestAdapter(pendingRequestList, new LandlordRequestAdapter.OnLandlordActionListener() {
                @Override
                public void onApprove(RentalRequest request) {
                    confirmApproveRequest(request);
                }

                @Override
                public void onReject(RentalRequest request) {
                    confirmRejectRequest(request);
                }
            });
            rvLandlordRequests.setAdapter(landlordRequestAdapter);
        }

        badgeHomeChatDot = findViewById(R.id.badgeHomeChatDot);
        View btnHomeChat = findViewById(R.id.btnHomeChat);
        if (btnHomeChat != null) {
            btnHomeChat.setOnClickListener(v -> startActivity(new Intent(this, ChatActivity.class)));
        }

        // Ánh xạ CardView đại diện cho từng thẻ phòng
        cardRecentRoom1 = findViewById(R.id.cardRecentRoom1);
        cardRecentRoom2 = findViewById(R.id.cardRecentRoom2);

        tvRecentRoom1 = findViewById(R.id.tvRecentRoom1);
        tvRecentRoomDesc1 = findViewById(R.id.tvRecentRoomDesc1);
        tvRecentStatus1 = findViewById(R.id.tvRecentStatus1);

        tvRecentRoom2 = findViewById(R.id.tvRecentRoom2);
        tvRecentRoomDesc2 = findViewById(R.id.tvRecentRoomDesc2);
        tvRecentStatus2 = findViewById(R.id.tvRecentStatus2);
    }

    private void displayGreeting() {
        Intent intent = getIntent();
        if (intent != null && intent.hasExtra("FULL_NAME")) {
            String fullName = intent.getStringExtra("FULL_NAME");
            if (fullName != null && !fullName.isEmpty()) {
                tvGreeting.setText("Xin chào, " + fullName + "!");
            }
        }
    }

    private void setupListeners() {
        if (btnHomeViewRooms != null) {
            btnHomeViewRooms.setOnClickListener(v -> {
                Intent intent = new Intent(LandlordHomeActivity.this, LandlordRoomListActivity.class);
                startActivity(intent);
            });
        }

        if (btnHomeNotification != null) {
            btnHomeNotification.setOnClickListener(v -> {
                Intent intent = new Intent(LandlordHomeActivity.this, com.example.renthub.ui.notification.NotificationActivity.class);
                startActivity(intent);
            });
        }

        View btnNavInvoice = findViewById(R.id.btnNavInvoice);
        if (btnNavInvoice != null) {
            btnNavInvoice.setOnClickListener(v -> {
                Intent intent = new Intent(LandlordHomeActivity.this, InvoiceListActivity.class);
                startActivity(intent);
            });
        }

        View btnNavIssues = findViewById(R.id.btnNavIssue);
        if (btnNavIssues != null) {
            btnNavIssues.setOnClickListener(v -> {
                Intent intent = new Intent(LandlordHomeActivity.this, com.example.renthub.ui.issue.IssueListActivity.class);
                intent.putExtra("USER_ROLE", "LANDLORD");
                startActivity(intent);
            });
        }

        View btnNavNews = findViewById(R.id.btnNavNews);
        if (btnNavNews != null) {
            btnNavNews.setOnClickListener(v -> {
                Intent intent = new Intent(LandlordHomeActivity.this, com.example.renthub.ui.community.CommunityActivity.class);
                intent.putExtra("USER_ROLE", "LANDLORD");
                startActivity(intent);
            });
        }

        View btnNavSettings = findViewById(R.id.btnNavSettings);
        if (btnNavSettings != null) {
            btnNavSettings.setOnClickListener(v -> {
                Intent intent = new Intent(LandlordHomeActivity.this, com.example.renthub.ui.settings.SettingsActivity.class);
                startActivity(intent);
            });
        }
    }

    private void loadDashboardData() {
        if (mAuth.getCurrentUser() == null) return;

        String uid = mAuth.getCurrentUser().getUid();

        db.collection("rooms")
                .whereEqualTo("landlordId", uid)
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    List<Room> roomList = new ArrayList<>();
                    List<String> myRoomIds = new ArrayList<>();
                    int occupied = 0;
                    int available = 0;
                    int maintenance = 0;

                    for (DocumentSnapshot doc : queryDocumentSnapshots) {
                        Room room = doc.toObject(Room.class);
                        if (room != null) {
                            room.setId(doc.getId());
                            roomList.add(room);
                            myRoomIds.add(doc.getId());

                            String status = room.getStatus() != null ? room.getStatus().toLowerCase() : "";
                            if (status.contains("thuê") || status.contains("occupied")) {
                                occupied++;
                            } else if (status.contains("trì") || status.contains("maintenance")) {
                                maintenance++;
                            } else if (status.contains("trống") || status.contains("available")) {
                                available++;
                            }
                        }
                    }

                    int total = roomList.size();

                    if (tvStat1 != null) tvStat1.setText(String.format(Locale.getDefault(), "%02d", total));
                    if (tvStat2 != null) tvStat2.setText(String.format(Locale.getDefault(), "%02d", occupied));
                    if (tvStat3 != null) tvStat3.setText(String.format(Locale.getDefault(), "%02d", available));
                    if (tvStat4 != null) tvStat4.setText(String.format(Locale.getDefault(), "%02d", maintenance));

                    updateRecentRoomsUI(roomList);
                    loadPendingRentalRequests(uid, myRoomIds);
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Lỗi tải dữ liệu: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void loadPendingRentalRequests(String uid, List<String> myRoomIds) {
        db.collection("rental_requests")
                .whereEqualTo("landlordId", uid)
                .whereEqualTo("status", "PENDING")
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    pendingRequestList.clear();
                    for (DocumentSnapshot doc : queryDocumentSnapshots) {
                        RentalRequest req = doc.toObject(RentalRequest.class);
                        if (req != null) {
                            req.setId(doc.getId());
                            pendingRequestList.add(req);
                        }
                    }

                    if (landlordRequestAdapter != null) {
                        landlordRequestAdapter.notifyDataSetChanged();
                    }

                    if (layoutLandlordRequestsSection != null) {
                        if (!pendingRequestList.isEmpty()) {
                            layoutLandlordRequestsSection.setVisibility(View.VISIBLE);
                            if (tvLandlordRequestsTitle != null) {
                                tvLandlordRequestsTitle.setText("Yêu cầu thuê phòng cần duyệt (" + pendingRequestList.size() + ")");
                            }
                        } else {
                            layoutLandlordRequestsSection.setVisibility(View.GONE);
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Lỗi tải yêu cầu thuê: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void confirmApproveRequest(RentalRequest request) {
        String tenantName = request.getTenantName() != null ? request.getTenantName() : "người thuê này";
        String roomName = request.getRoomName() != null ? request.getRoomName() : "phòng trọ";

        new AlertDialog.Builder(this)
                .setTitle("Duyệt yêu cầu thuê phòng")
                .setMessage("Bạn có chắc chắn đồng ý cho " + tenantName + " thuê " + roomName + " không?\nSau khi duyệt, phòng sẽ chuyển sang trạng thái 'Đang thuê'.")
                .setPositiveButton("Duyệt ngay", (dialog, which) -> executeApproveRequest(request))
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void executeApproveRequest(RentalRequest request) {
        if (request.getId() == null || request.getRoomId() == null) return;

        String landlordUid = mAuth.getCurrentUser() != null ? mAuth.getCurrentUser().getUid() : "";
        String roomId = request.getRoomId();
        String requestId = request.getId();

        // 1. Cập nhật room: status = "Đang thuê", tenantId, tenantName, tenantPhone, occupants
        Map<String, Object> roomUpdates = new HashMap<>();
        roomUpdates.put("status", "Đang thuê");
        roomUpdates.put("tenantId", request.getTenantId());
        roomUpdates.put("tenantName", request.getTenantName());
        roomUpdates.put("tenantPhone", request.getTenantPhone());
        roomUpdates.put("occupants", request.getOccupants());

        db.collection("rooms").document(roomId)
                .update(roomUpdates)
                .addOnSuccessListener(unused -> {
                    // 2. Chuyển đơn này sang APPROVED
                    db.collection("rental_requests").document(requestId)
                            .update("status", "APPROVED")
                            .addOnSuccessListener(aVoid -> {
                                // 3. Tự động từ chối mọi đơn PENDING khác của cùng phòng đó
                                db.collection("rental_requests")
                                        .whereEqualTo("landlordId", landlordUid)
                                        .whereEqualTo("roomId", roomId)
                                        .whereEqualTo("status", "PENDING")
                                        .get()
                                        .addOnSuccessListener(snap -> {
                                            for (DocumentSnapshot doc : snap.getDocuments()) {
                                                if (!doc.getId().equals(requestId)) {
                                                    doc.getReference().update(
                                                            "status", "REJECTED",
                                                            "rejectReason", "Phòng đã được cho thuê"
                                                    );
                                                }
                                            }
                                            Toast.makeText(this, "Đã duyệt yêu cầu thuê phòng thành công!", Toast.LENGTH_SHORT).show();
                                            loadDashboardData();
                                        })
                                        .addOnFailureListener(e -> {
                                            Toast.makeText(this, "Đã duyệt yêu cầu thuê phòng thành công!", Toast.LENGTH_SHORT).show();
                                            loadDashboardData();
                                        });
                            })
                            .addOnFailureListener(e -> {
                                Toast.makeText(this, "Lỗi cập nhật yêu cầu: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                                loadDashboardData();
                            });
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Lỗi cập nhật phòng: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void confirmRejectRequest(RentalRequest request) {
        String tenantName = request.getTenantName() != null ? request.getTenantName() : "người thuê này";

        new AlertDialog.Builder(this)
                .setTitle("Từ chối yêu cầu thuê phòng")
                .setMessage("Bạn có chắc chắn muốn từ chối yêu cầu thuê phòng của " + tenantName + " không?")
                .setPositiveButton("Từ chối", (dialog, which) -> executeRejectRequest(request))
                .setNegativeButton("Hủy", null)
                .show();
    }

    private void executeRejectRequest(RentalRequest request) {
        if (request.getId() == null) return;

        db.collection("rental_requests").document(request.getId())
                .update("status", "REJECTED", "rejectReason", "Chủ trọ đã từ chối yêu cầu thuê")
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Đã từ chối yêu cầu thuê phòng", Toast.LENGTH_SHORT).show();
                    loadDashboardData();
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Lỗi cập nhật: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void updateRecentRoomsUI(List<Room> rooms) {
        if (rooms == null || rooms.isEmpty()) {
            if (cardRecentRoom1 != null) cardRecentRoom1.setVisibility(View.GONE);
            if (cardRecentRoom2 != null) cardRecentRoom2.setVisibility(View.GONE);
            return;
        }

        if (cardRecentRoom1 != null) {
            cardRecentRoom1.setVisibility(View.VISIBLE);
            bindRoomDataToView(rooms.get(0), tvRecentRoom1, tvRecentRoomDesc1, tvRecentStatus1);
        }

        if (rooms.size() > 1) {
            if (cardRecentRoom2 != null) {
                cardRecentRoom2.setVisibility(View.VISIBLE);
                bindRoomDataToView(rooms.get(1), tvRecentRoom2, tvRecentRoomDesc2, tvRecentStatus2);
            }
        } else {
            if (cardRecentRoom2 != null) {
                cardRecentRoom2.setVisibility(View.GONE);
            }
        }
    }

    private void bindRoomDataToView(Room room, TextView tvName, TextView tvDesc, TextView tvStatus) {
        if (tvName != null) tvName.setText(room.getName());

        if (tvDesc != null) {
            String area = room.getArea() != null ? (room.getArea().contains("m²") ? room.getArea() : room.getArea() + " m²") : "";
            String price = room.getPrice() != null ? (room.getPrice().contains("đ") ? room.getPrice() : room.getPrice() + "đ/tháng") : "";
            tvDesc.setText(area + " • " + price);
        }

        if (tvStatus != null) {
            tvStatus.setVisibility(View.VISIBLE);
            String status = room.getStatus() != null ? room.getStatus().toLowerCase() : "";
            if (status.contains("thuê") || status.contains("occupied")) {
                tvStatus.setText("Đang thuê");
                tvStatus.setTextColor(Color.parseColor("#2563A6"));
            } else if (status.contains("trì") || status.contains("maintenance")) {
                tvStatus.setText("Bảo trì");
                tvStatus.setTextColor(Color.parseColor("#B7791F"));
            } else {
                tvStatus.setText("Còn trống");
                tvStatus.setTextColor(Color.parseColor("#148369"));
            }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();

        com.google.firebase.auth.FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        if (unreadChatListener != null) {
            unreadChatListener.remove();
        }

        unreadChatListener = chatRepository.watchUnread(
                user.getUid(),
                (snapshot, error) -> {
                    if (error != null) {
                        android.util.Log.e("RentHubHome", "Lỗi theo dõi tin nhắn chưa đọc", error);
                        return;
                    }

                    if (badgeHomeChatDot != null && snapshot != null) {
                        badgeHomeChatDot.setVisibility(snapshot.isEmpty() ? View.GONE : View.VISIBLE);
                    }
                }
        );
    }

    @Override
    protected void onStop() {
        if (unreadChatListener != null) {
            unreadChatListener.remove();
            unreadChatListener = null;
        }
        super.onStop();
    }
}