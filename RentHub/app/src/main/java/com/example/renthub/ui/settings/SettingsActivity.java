package com.example.renthub.ui.settings;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.example.renthub.R;
import com.example.renthub.ui.auth.EditProfileActivity;
import com.example.renthub.ui.auth.LoginActivity;
import com.example.renthub.ui.chat.ChatActivity;
import com.example.renthub.ui.chat.ChatRepository;
import com.example.renthub.ui.invoice.Invoice;
import com.example.renthub.ui.invoice.InvoiceListActivity;
import com.example.renthub.ui.invoice.TenantInvoiceDetailActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.HashMap;
import java.util.Map;

public class SettingsActivity extends AppCompatActivity {

    private ImageButton btnBack;
    private ImageView imgSettingsAvatar;
    private TextView tvSettingsName, tvSettingsEmail, tvSettingsPhone, tvSettingsRoleBadge;
    private SwitchMaterial switchPushNotifications;

    private FirebaseAuth mAuth;
    private FirebaseFirestore db;
    private final ChatRepository chatRepository = new ChatRepository();
    private ListenerRegistration chatBadgeListener;
    private View badgeHomeChatDot;
    private SharedPreferences prefs;
    private String currentRole = "";

    private static final String PREF_NAME = "RentHubPrefs";
    private static final String KEY_PUSH_NOTIFICATIONS = "PUSH_NOTIFICATIONS_ENABLED";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        mAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);

        initViews();
        loadUserProfile();
        setupPushNotificationSwitch();
        setupListeners();
        setupChatNavigation();
    }

    private void setupChatNavigation() {
        badgeHomeChatDot = findViewById(R.id.badgeHomeChatDot);
        View btnHomeChat = findViewById(R.id.btnHomeChat);
        if (btnHomeChat != null) {
            btnHomeChat.setOnClickListener(v ->
                    startActivity(new Intent(this, ChatActivity.class)));
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (badgeHomeChatDot == null) return;

        if (chatBadgeListener != null) {
            chatBadgeListener.remove();
            chatBadgeListener = null;
        }

        badgeHomeChatDot.setVisibility(View.GONE);
        FirebaseUser user = mAuth.getCurrentUser();
        if (user == null) return;

        // Chỉ theo dõi tin chưa đọc trong lúc màn hình đang hiển thị.
        chatBadgeListener = chatRepository.watchUnread(user.getUid(), (snapshot, error) -> {
            if (error != null) {
                android.util.Log.e("RentHubChatBadge", "Lỗi theo dõi tin nhắn chưa đọc", error);
                return;
            }

            if (snapshot != null) {
                badgeHomeChatDot.setVisibility(snapshot.isEmpty() ? View.GONE : View.VISIBLE);
            }
        });
    }

    @Override
    protected void onStop() {
        if (chatBadgeListener != null) {
            chatBadgeListener.remove();
            chatBadgeListener = null;
        }
        super.onStop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadUserProfile();
    }

    private void initViews() {
        btnBack = findViewById(R.id.btnBack);
        imgSettingsAvatar = findViewById(R.id.imgSettingsAvatar);
        tvSettingsName = findViewById(R.id.tvSettingsName);
        tvSettingsEmail = findViewById(R.id.tvSettingsEmail);
        tvSettingsPhone = findViewById(R.id.tvSettingsPhone);
        tvSettingsRoleBadge = findViewById(R.id.tvSettingsRoleBadge);
        switchPushNotifications = findViewById(R.id.switchPushNotifications);
    }

    private void loadUserProfile() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        if (currentUser.getEmail() != null) {
            tvSettingsEmail.setText(currentUser.getEmail());
        }

        db.collection("users").document(currentUser.getUid())
                .get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        String fullName = doc.getString("fullName");
                        String phone = doc.getString("phone");
                        String role = doc.getString("role");
                        String avatarUrl = doc.getString("avatarUrl");

                        if (!TextUtils.isEmpty(fullName)) {
                            tvSettingsName.setText(fullName);
                        } else if (currentUser.getDisplayName() != null) {
                            tvSettingsName.setText(currentUser.getDisplayName());
                        }

                        if (!TextUtils.isEmpty(phone)) {
                            tvSettingsPhone.setText(phone);
                        }

                        if (imgSettingsAvatar != null) {
                            if (!TextUtils.isEmpty(avatarUrl)) {
                                imgSettingsAvatar.setImageTintList(null); // Xóa lớp phủ màu xanh
                                Glide.with(this)
                                        .load(avatarUrl)
                                        .circleCrop()
                                        .placeholder(R.drawable.ic_user)
                                        .error(R.drawable.ic_user)
                                        .into(imgSettingsAvatar);
                            } else {
                                imgSettingsAvatar.setImageResource(R.drawable.ic_user);
                                imgSettingsAvatar.setImageTintList(ColorStateList.valueOf(Color.parseColor("#148369")));
                            }
                        }

                        currentRole = role != null ? role : "";
                        boolean isLandlord = currentRole.equalsIgnoreCase("LANDLORD")
                                || currentRole.equalsIgnoreCase("CHỦ TRỌ")
                                || currentRole.toLowerCase().contains("chủ");

                        if (isLandlord) {
                            tvSettingsRoleBadge.setText("CHỦ TRỌ");
                            tvSettingsRoleBadge.setTextColor(Color.parseColor("#148369"));
                            tvSettingsRoleBadge.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#E3F5ED")));
                        } else {
                            tvSettingsRoleBadge.setText("NGƯỜI THUÊ");
                            tvSettingsRoleBadge.setTextColor(Color.parseColor("#2563A6"));
                            tvSettingsRoleBadge.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#EAF1FC")));
                        }
                    }
                });
    }

    private void setupPushNotificationSwitch() {
        if (switchPushNotifications == null) return;

        boolean isEnabled = prefs.getBoolean(KEY_PUSH_NOTIFICATIONS, true);
        switchPushNotifications.setChecked(isEnabled);

        switchPushNotifications.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean(KEY_PUSH_NOTIFICATIONS, isChecked).apply();

            FirebaseUser currentUser = mAuth.getCurrentUser();
            if (currentUser != null) {
                Map<String, Object> updateData = new HashMap<>();
                updateData.put("notificationsEnabled", isChecked);
                db.collection("users").document(currentUser.getUid()).update(updateData);
            }

            if (isChecked) {
                Toast.makeText(this, "Đã bật nhận thông báo push", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Đã tắt nhận thông báo push", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setupListeners() {
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        // CHUYỂN TAB BOTTOM NAVIGATION
        View btnNavRoom = findViewById(R.id.btnNavRoom);
        if (btnNavRoom != null) {
            btnNavRoom.setOnClickListener(v -> finish());
        }

        View btnNavInvoice = findViewById(R.id.btnNavInvoice);
        if (btnNavInvoice != null) {
            btnNavInvoice.setOnClickListener(v -> {
                boolean isLandlord = currentRole.equalsIgnoreCase("LANDLORD")
                        || currentRole.equalsIgnoreCase("CHỦ TRỌ")
                        || currentRole.toLowerCase().contains("chủ");

                if (isLandlord) {
                    startActivity(new Intent(SettingsActivity.this, InvoiceListActivity.class));
                    finish();
                } else {
                    loadTenantInvoiceAndNavigate();
                }
            });
        }

        View btnNavIssue = findViewById(R.id.btnNavIssue);
        if (btnNavIssue != null) {
            btnNavIssue.setOnClickListener(v -> {
                startActivity(new Intent(SettingsActivity.this, com.example.renthub.ui.issue.IssueListActivity.class));
                finish();
            });
        }

        View btnNavNews = findViewById(R.id.btnNavNews);
        if (btnNavNews != null) {
            btnNavNews.setOnClickListener(v -> {
                startActivity(new Intent(SettingsActivity.this, com.example.renthub.ui.community.CommunityActivity.class));
                finish();
            });
        }

        findViewById(R.id.itemEditProfile).setOnClickListener(v -> {
            FirebaseUser user = mAuth.getCurrentUser();
            if (user != null) {
                Intent intent = new Intent(SettingsActivity.this, EditProfileActivity.class);
                intent.putExtra("UID", user.getUid());
                intent.putExtra("ROLE", currentRole);
                startActivity(intent);
            }
        });

        findViewById(R.id.itemChangePassword).setOnClickListener(v -> {
            Intent intent = new Intent(SettingsActivity.this, ChangePasswordActivity.class);
            startActivity(intent);
        });

        findViewById(R.id.itemNotifications).setOnClickListener(v -> {
            if (switchPushNotifications != null) {
                switchPushNotifications.setChecked(!switchPushNotifications.isChecked());
            }
        });

        findViewById(R.id.itemLanguage).setOnClickListener(v ->
                Toast.makeText(this, "Ngôn ngữ mặc định: Tiếng Việt", Toast.LENGTH_SHORT).show()
        );

        findViewById(R.id.itemTerms).setOnClickListener(v ->
                Toast.makeText(this, "Điều khoản & Chính sách bảo mật RentHub 2026", Toast.LENGTH_SHORT).show()
        );

        View btnLogout = findViewById(R.id.btnDoLogout);
        if (btnLogout != null) {
            btnLogout.setOnClickListener(v -> showLogoutConfirmDialog());
        }
    }

    private void loadTenantInvoiceAndNavigate() {
        FirebaseUser currentUser = mAuth.getCurrentUser();
        if (currentUser == null) return;

        String uid = currentUser.getUid();

        // Lọc trực tiếp theo tenantId để đúng với Firestore Security Rules
        db.collection("invoices")
                .whereEqualTo("tenantId", uid)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (!querySnapshot.isEmpty()) {
                        openTenantInvoiceDetail(querySnapshot.getDocuments().get(0));
                    } else {
                        Toast.makeText(this, "Bạn chưa có hóa đơn thanh toán nào!", Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Bạn chưa có hóa đơn thanh toán nào!", Toast.LENGTH_SHORT).show()
                );
    }

    private void openTenantInvoiceDetail(DocumentSnapshot doc) {
        Invoice invoice = doc.toObject(Invoice.class);
        if (invoice != null) {
            invoice.setId(doc.getId());
            Intent intent = new Intent(SettingsActivity.this, TenantInvoiceDetailActivity.class);
            intent.putExtra(TenantInvoiceDetailActivity.EXTRA_INVOICE, invoice);
            startActivity(intent);
            finish();
        }
    }

    private void showLogoutConfirmDialog() {
        new MaterialAlertDialogBuilder(this)
                .setTitle("Đăng xuất tài khoản")
                .setMessage("Bạn có chắc chắn muốn đăng xuất khỏi ứng dụng RentHub không?")
                .setNegativeButton("Hủy", (dialog, which) -> dialog.dismiss())
                .setPositiveButton("Đăng xuất", (dialog, which) -> performLogout())
                .show();
    }

    private void performLogout() {
        mAuth.signOut();
        Toast.makeText(SettingsActivity.this, "Đã đăng xuất thành công!", Toast.LENGTH_SHORT).show();
        Intent intent = new Intent(SettingsActivity.this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finishAffinity();
    }
}