package com.example.renthub.ui.home;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.renthub.R;
import com.example.renthub.ui.chat.ChatActivity;
import com.example.renthub.ui.chat.ChatRepository;
import com.example.renthub.ui.invoice.Invoice;
import com.example.renthub.ui.invoice.TenantInvoiceDetailActivity;
import com.example.renthub.ui.room.RentalRequest;
import com.example.renthub.ui.room.RentalRequestAdapter;
import com.example.renthub.ui.room.Room;
import com.example.renthub.ui.room.RoomAdapter;
import com.example.renthub.ui.room.RoomDetailActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.List;

public class TenantHomeActivity extends AppCompatActivity {

    private final ChatRepository chatRepository = new ChatRepository();
    private ListenerRegistration unreadChatListener;
    private View badgeHomeChatDot;
    private FirebaseFirestore db;
    private FirebaseAuth auth;

    private RecyclerView recyclerViewAvailableRooms;
    private TextView tvEmptyAvailableRooms;
    private RoomAdapter roomAdapter;
    private final List<Room> availableRoomList = new ArrayList<>();
    private final ArrayList<String> rentedRoomIds = new ArrayList<>();
    private final ArrayList<String> rentedRoomNames = new ArrayList<>();

    private View layoutRentalRequestsSection;
    private RecyclerView rvMyRentalRequests;
    private RentalRequestAdapter rentalRequestAdapter;
    private final List<RentalRequest> myRentalRequests = new ArrayList<>();

    private MaterialCardView cardRecentRoom1;
    private View cardRecentRoom2;
    private MaterialButton btnHomeViewRooms;
    private Room myRentedRoom;

    private View badgeHomeNotificationDot;
    private android.widget.ImageButton btnHomeNotification;
    private ListenerRegistration notificationListener;
    private boolean isFirstNotifLoad = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        initViews();
        setupTenantUI();
        setupRentalRequestsRecyclerView();
        setupRoomRecyclerView();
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
        loadMyRentedRoomInfo();
        loadMyRentalRequests();
        loadAvailableRoomsFromFirebase();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (notificationListener != null) {
            notificationListener.remove();
        }
    }

    private void listenToTenantNotifications() {
        if (auth.getCurrentUser() == null) return;

        // Nếu chưa thuê phòng -> ngắt lắng nghe thông báo từ chủ trọ cũ
        if (myRentedRoom == null) {
            if (notificationListener != null) {
                notificationListener.remove();
                notificationListener = null;
            }
            if (badgeHomeNotificationDot != null) badgeHomeNotificationDot.setVisibility(View.GONE);
            if (btnHomeNotification != null) btnHomeNotification.setColorFilter(Color.parseColor("#14344B"));
            return;
        }

        String uid = auth.getCurrentUser().getUid();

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
                                        Toast.makeText(TenantHomeActivity.this, "🔔 " + notif.getTitle() + "\n" + notif.getBody(), Toast.LENGTH_LONG).show();
                                    }
                                } catch (Exception ex) {
                                    android.util.Log.e("TenantHome", "Lỗi nạp thông báo", ex);
                                }
                            }
                        }
                    }
                    isFirstNotifLoad = false;
                });
    }

    private void initViews() {
        cardRecentRoom1 = findViewById(R.id.cardRecentRoom1);
        cardRecentRoom2 = findViewById(R.id.cardRecentRoom2);
        btnHomeNotification = findViewById(R.id.btnHomeNotification);
        badgeHomeNotificationDot = findViewById(R.id.badgeHomeNotificationDot);
        btnHomeViewRooms = findViewById(R.id.btnHomeViewRooms);
        recyclerViewAvailableRooms = findViewById(R.id.recyclerViewAvailableRooms);
        tvEmptyAvailableRooms = findViewById(R.id.tvEmptyAvailableRooms);

        layoutRentalRequestsSection = findViewById(R.id.layoutRentalRequestsSection);
        rvMyRentalRequests = findViewById(R.id.rvMyRentalRequests);

        // Ẩn thẻ phòng tĩnh số 2 trong giao diện gốc của chủ trọ
        if (cardRecentRoom2 != null) {
            cardRecentRoom2.setVisibility(View.GONE);
        }

        View cardStat4 = findViewById(R.id.cardStat4);
        View spaceStat4 = findViewById(R.id.spaceStat4);
        if (cardStat4 != null) cardStat4.setVisibility(View.GONE);
        if (spaceStat4 != null) spaceStat4.setVisibility(View.GONE);
        badgeHomeChatDot = findViewById(R.id.badgeHomeChatDot);

        View btnHomeChat = findViewById(R.id.btnHomeChat);
        if (btnHomeChat != null) {
            btnHomeChat.setOnClickListener(v -> {
                if (myRentedRoom == null) {
                    Toast.makeText(this, "Bạn cần thuê phòng để nhắn tin với chủ trọ!", Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent intent = new Intent(this, ChatActivity.class);
                intent.putExtra("LANDLORD_ID", myRentedRoom.getLandlordId());
                intent.putExtra("LANDLORD_NAME", myRentedRoom.getLandlordName());
                startActivity(intent);
            });
        }
    }

    private void setupTenantUI() {
        setText(R.id.tvHomeRole, "NGƯỜI THUÊ");

        Intent intent = getIntent();
        if (intent != null && intent.hasExtra("FULL_NAME")) {
            String fullName = intent.getStringExtra("FULL_NAME");
            setText(R.id.tvGreeting, "Xin chào, " + fullName + "!");
        } else {
            FirebaseUser user = auth.getCurrentUser();
            if (user != null && user.getDisplayName() != null && !user.getDisplayName().isEmpty()) {
                setText(R.id.tvGreeting, "Xin chào, " + user.getDisplayName() + "!");
            } else {
                setText(R.id.tvGreeting, "Xin chào, Người thuê!");
            }
        }

        setText(R.id.tvHomeSubtitle, "Không gian sống của bạn, trong tầm tay");
        setText(R.id.tvHeroTitle, "Quản lý phòng thuê");
        setText(R.id.tvHeroSubtitle, "Theo dõi phòng đang thuê và các dịch vụ tiện ích.");
        if (btnHomeViewRooms != null) {
            btnHomeViewRooms.setText("Phòng của tôi");
        }

        setText(R.id.tvStat1, "00");
        setText(R.id.tvStat2, "00");
        setText(R.id.tvStat3, "00");

        setText(R.id.tvStatLabel1, "Phòng của tôi");
        setText(R.id.tvStatLabel2, "Hóa đơn");
        setText(R.id.tvStatLabel3, "Sự cố");

        setText(R.id.tvRoomSectionTitle, "Danh sách phòng lân cận còn trống");
    }

    private void setupRentalRequestsRecyclerView() {
        if (rvMyRentalRequests != null) {
            rvMyRentalRequests.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false));
            rentalRequestAdapter = new RentalRequestAdapter(myRentalRequests, request -> {
                if (request.getRoomId() != null && !request.getRoomId().isEmpty()) {
                    db.collection("rooms").document(request.getRoomId()).get()
                            .addOnSuccessListener(doc -> {
                                if (doc.exists()) {
                                    Room room = doc.toObject(Room.class);
                                    if (room != null) {
                                        room.setId(doc.getId());
                                        Intent intent = new Intent(TenantHomeActivity.this, RoomDetailActivity.class);
                                        intent.putExtra(RoomDetailActivity.EXTRA_ROOM, room);
                                        startActivity(intent);
                                    }
                                } else {
                                    Toast.makeText(TenantHomeActivity.this, "Yêu cầu: " + request.getRoomName(), Toast.LENGTH_SHORT).show();
                                }
                            });
                }
            });
            rvMyRentalRequests.setAdapter(rentalRequestAdapter);
        }
    }

    private void setupRoomRecyclerView() {
        if (recyclerViewAvailableRooms != null) {
            recyclerViewAvailableRooms.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false));
            roomAdapter = new RoomAdapter(availableRoomList, false, new RoomAdapter.OnRoomActionListener() {
                @Override
                public void onView(Room room) {
                    Intent intent = new Intent(TenantHomeActivity.this, RoomDetailActivity.class);
                    intent.putExtra(RoomDetailActivity.EXTRA_ROOM, room);
                    startActivity(intent);
                }

                @Override
                public void onDelete(Room room) {
                    // Người thuê không có quyền xoá phòng
                }
            });
            recyclerViewAvailableRooms.setAdapter(roomAdapter);
            recyclerViewAvailableRooms.setVisibility(View.VISIBLE);
        }
    }

    private void setupListeners() {
        // Nút hoặc thẻ "Phòng của tôi"
        View.OnClickListener openMyRoomListener = v -> {
            if (myRentedRoom != null) {
                Intent intent = new Intent(TenantHomeActivity.this, RoomDetailActivity.class);
                intent.putExtra(RoomDetailActivity.EXTRA_ROOM, myRentedRoom);
                startActivity(intent);
            } else {
                Toast.makeText(this, "Bạn chưa thuê phòng nào. Hãy chọn phòng bên dưới để đăng ký!", Toast.LENGTH_SHORT).show();
            }
        };

        if (btnHomeViewRooms != null) {
            btnHomeViewRooms.setOnClickListener(openMyRoomListener);
        }

        if (cardRecentRoom1 != null) {
            cardRecentRoom1.setOnClickListener(openMyRoomListener);
        }

        // Thông báo (chuông)
        View btnHomeNotif = findViewById(R.id.btnHomeNotification);
        if (btnHomeNotif != null) {
            btnHomeNotif.setOnClickListener(v -> {
                if (myRentedRoom == null) {
                    Toast.makeText(this, "Bạn chưa thuê phòng nên không có thông báo từ chủ trọ!", Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent intent = new Intent(TenantHomeActivity.this, com.example.renthub.ui.notification.NotificationActivity.class);
                startActivity(intent);
            });
        }

        // Hóa đơn
        View btnNavInvoice = findViewById(R.id.btnNavInvoice);
        if (btnNavInvoice != null) {
            btnNavInvoice.setOnClickListener(v -> {
                if (myRentedRoom == null) {
                    Toast.makeText(this, "Bạn chưa thuê phòng nào nên chưa có hóa đơn!", Toast.LENGTH_SHORT).show();
                    return;
                }
                loadTenantInvoiceAndNavigate();
            });
        }

        // Bảng tin
        View btnNavNews = findViewById(R.id.btnNavNews);
        if (btnNavNews != null) {
            btnNavNews.setOnClickListener(v -> {
                if (myRentedRoom == null) {
                    Toast.makeText(this, "Bạn chưa thuê phòng nên không thể xem bảng tin!", Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent intent = new Intent(TenantHomeActivity.this, com.example.renthub.ui.community.CommunityActivity.class);
                intent.putExtra("USER_ROLE", "TENANT");
                intent.putExtra("LANDLORD_ID", myRentedRoom.getLandlordId());
                startActivity(intent);
            });
        }

        // Cài đặt
        View btnNavSettings = findViewById(R.id.btnNavSettings);
        if (btnNavSettings != null) {
            btnNavSettings.setOnClickListener(v -> {
                Intent intent = new Intent(TenantHomeActivity.this, com.example.renthub.ui.settings.SettingsActivity.class);
                startActivity(intent);
            });
        }

        // Sự cố (Bottom nav & thẻ Stat3)
        View.OnClickListener openIssueListener = v -> {
            if (myRentedRoom == null || rentedRoomIds.isEmpty()) {
                Toast.makeText(this, "Bạn cần thuê phòng để có thể báo cáo sự cố!", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(TenantHomeActivity.this, com.example.renthub.ui.issue.IssueListActivity.class);
            intent.putExtra("USER_ROLE", "TENANT");
            intent.putStringArrayListExtra("EXTRA_ROOM_IDS", rentedRoomIds);
            intent.putStringArrayListExtra("EXTRA_ROOM_NAMES", rentedRoomNames);
            startActivity(intent);
        };

        View cardIssue = findViewById(R.id.btnNavIssue);
        if (cardIssue != null) {
            cardIssue.setOnClickListener(openIssueListener);
        }

        View cardStat3 = findViewById(R.id.cardStat3);
        if (cardStat3 != null) {
            cardStat3.setOnClickListener(openIssueListener);
        }
    }

    private void loadTenantInvoiceAndNavigate() {
        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null || myRentedRoom == null || myRentedRoom.getId() == null) {
            Toast.makeText(this, "Bạn chưa thuê phòng nào!", Toast.LENGTH_SHORT).show();
            return;
        }

        db.collection("invoices")
                .whereEqualTo("tenantId", currentUser.getUid())
                .whereEqualTo("roomId", myRentedRoom.getId())
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    Invoice activeInvoice = null;
                    for (DocumentSnapshot doc : querySnapshot) {
                        String status = doc.getString("status");
                        if (status == null || !status.equalsIgnoreCase("CANCELLED")) {
                            activeInvoice = doc.toObject(Invoice.class);
                            if (activeInvoice != null) {
                                activeInvoice.setId(doc.getId());
                                break;
                            }
                        }
                    }

                    if (activeInvoice != null) {
                        Intent intent = new Intent(TenantHomeActivity.this, TenantInvoiceDetailActivity.class);
                        intent.putExtra(TenantInvoiceDetailActivity.EXTRA_INVOICE, activeInvoice);
                        startActivity(intent);
                    } else {
                        Toast.makeText(this, "Phòng của bạn chưa có hóa đơn nào!", Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Lỗi tải hóa đơn: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void loadMyRentedRoomInfo() {
        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null) return;

        String currentUserId = currentUser.getUid();

        db.collection("rooms")
                .whereEqualTo("tenantId", currentUserId)
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    int rentedCount = queryDocumentSnapshots.size();
                    setText(R.id.tvStat1, String.format(java.util.Locale.getDefault(), "%02d", rentedCount));

                    rentedRoomIds.clear();
                    rentedRoomNames.clear();

                    if (!queryDocumentSnapshots.isEmpty()) {
                        for (DocumentSnapshot doc : queryDocumentSnapshots) {
                            Room room = doc.toObject(Room.class);
                            if (room != null) {
                                String rId = doc.getId();
                                String rName = room.getName() != null ? room.getName() : "Phòng " + rId;
                                rentedRoomIds.add(rId);
                                rentedRoomNames.add(rName);
                            }
                        }

                        DocumentSnapshot doc = queryDocumentSnapshots.getDocuments().get(0);
                        myRentedRoom = doc.toObject(Room.class);
                        if (myRentedRoom != null) {
                            myRentedRoom.setId(doc.getId());

                            setText(R.id.tvRoomSectionTitle, "Phòng đang thuê của tôi (" + rentedCount + " phòng)");
                            if (cardRecentRoom1 != null) {
                                cardRecentRoom1.setVisibility(View.VISIBLE);
                            }
                            setText(R.id.tvRecentRoom1, myRentedRoom.getName());
                            setText(R.id.tvRecentRoomDesc1, (myRentedRoom.getArea() != null ? myRentedRoom.getArea() : "") +
                                    " • " + (myRentedRoom.getPrice() != null ? myRentedRoom.getPrice() : "") + "đ/tháng");
                            setText(R.id.tvRecentStatus1, "Đang thuê");

                            TextView tvStatus = findViewById(R.id.tvRecentStatus1);
                            if (tvStatus != null) {
                                tvStatus.setTextColor(Color.parseColor("#2563A6"));
                            }
                        }
                    } else {
                        myRentedRoom = null;
                        setText(R.id.tvRoomSectionTitle, "Phòng đang thuê");
                        if (cardRecentRoom1 != null) {
                            cardRecentRoom1.setVisibility(View.GONE);
                        }
                        if (badgeHomeChatDot != null) {
                            badgeHomeChatDot.setVisibility(View.GONE);
                        }
                    }

                    // Cập nhật lại lắng nghe thông báo theo trạng thái phòng hiện tại
                    listenToTenantNotifications();
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Không thể tải thông tin phòng của bạn", Toast.LENGTH_SHORT).show());
    }

    private void loadMyRentalRequests() {
        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser == null) return;

        db.collection("rental_requests")
                .whereEqualTo("tenantId", currentUser.getUid())
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    myRentalRequests.clear();
                    for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                        RentalRequest request = doc.toObject(RentalRequest.class);
                        if (request != null) {
                            request.setId(doc.getId());
                            myRentalRequests.add(request);
                        }
                    }

                    if (rentalRequestAdapter != null) {
                        rentalRequestAdapter.notifyDataSetChanged();
                    }

                    if (layoutRentalRequestsSection != null) {
                        layoutRentalRequestsSection.setVisibility(myRentalRequests.isEmpty() ? View.GONE : View.VISIBLE);
                    }
                })
                .addOnFailureListener(e -> {});
    }

    private void loadAvailableRoomsFromFirebase() {
        db.collection("rooms")
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    availableRoomList.clear();

                    for (QueryDocumentSnapshot document : queryDocumentSnapshots) {
                        Room room = document.toObject(Room.class);
                        if (room != null) {
                            room.setId(document.getId());

                            String status = room.getStatus() != null ? room.getStatus().toLowerCase() : "";
                            boolean isAvailable = status.contains("trống") || (!status.contains("thuê") && !room.isFull());

                            if (isAvailable) {
                                availableRoomList.add(room);
                            }
                        }
                    }

                    if (roomAdapter != null) {
                        roomAdapter.notifyDataSetChanged();
                    }

                    if (tvEmptyAvailableRooms != null) {
                        tvEmptyAvailableRooms.setVisibility(availableRoomList.isEmpty() ? View.VISIBLE : View.GONE);
                    }
                })
                .addOnFailureListener(e -> {});
    }

    private void setText(int id, String text) {
        TextView view = findViewById(id);
        if (view != null) {
            view.setText(text);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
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
                        // Chỉ hiện chấm đỏ tin nhắn khi đang có phòng thuê
                        boolean showDot = myRentedRoom != null && !snapshot.isEmpty();
                        badgeHomeChatDot.setVisibility(showDot ? View.VISIBLE : View.GONE);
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