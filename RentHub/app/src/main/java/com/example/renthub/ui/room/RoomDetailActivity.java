package com.example.renthub.ui.room;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.bumptech.glide.Glide;
import com.example.renthub.R;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class RoomDetailActivity extends AppCompatActivity {

    public static final String EXTRA_ROOM = "EXTRA_ROOM";

    private ImageButton btnBack, btnCallTenant, btnCallLandlord;
    private MaterialButton btnEditRoomBottom, btnRentRoomBottom, btnCancelRentRoom;
    private TextView tvDetailRoomName, tvDetailLocation, tvDetailStatus, tvDetailPrice, tvDetailArea, tvDetailOccupancy;
    private TextView tvDetailLandlordName, tvDetailLandlordPhone;
    private TextView tvDetailTenantName, tvDetailTenantPhone, tvImageCounter, tvOccupantsTitle;
    private MaterialCardView cardStatusBadge;
    private ViewPager2 vpRoomImages;
    private FrameLayout flImageContainer;
    private LinearLayout containerDetailOccupants;

    private Room currentRoom;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_room_detail);

        initViews();
        getIntentData();
        setupListeners();
    }

    private void initViews() {
        btnBack = findViewById(R.id.btnBack);
        btnEditRoomBottom = findViewById(R.id.btnEditRoomBottom);
        btnRentRoomBottom = findViewById(R.id.btnRentRoomBottom);
        btnCancelRentRoom = findViewById(R.id.btnCancelRentRoom);
        btnCallTenant = findViewById(R.id.btnCallTenant);
        btnCallLandlord = findViewById(R.id.btnCallLandlord);

        tvDetailRoomName = findViewById(R.id.tvDetailRoomName);
        tvDetailLocation = findViewById(R.id.tvDetailLocation);
        tvDetailStatus = findViewById(R.id.tvDetailStatus);
        tvDetailPrice = findViewById(R.id.tvDetailPrice);
        tvDetailArea = findViewById(R.id.tvDetailArea);
        tvDetailOccupancy = findViewById(R.id.tvDetailOccupancy);

        tvDetailLandlordName = findViewById(R.id.tvDetailLandlordName);
        tvDetailLandlordPhone = findViewById(R.id.tvDetailLandlordPhone);

        tvDetailTenantName = findViewById(R.id.tvDetailTenantName);
        tvDetailTenantPhone = findViewById(R.id.tvDetailTenantPhone);
        tvImageCounter = findViewById(R.id.tvImageCounter);
        cardStatusBadge = findViewById(R.id.cardStatusBadge);

        vpRoomImages = findViewById(R.id.vpRoomImages);
        flImageContainer = findViewById(R.id.flImageContainer);

        tvOccupantsTitle = findViewById(R.id.tvOccupantsTitle);
        containerDetailOccupants = findViewById(R.id.containerDetailOccupants);
    }

    private void getIntentData() {
        if (getIntent() != null && getIntent().hasExtra(EXTRA_ROOM)) {
            currentRoom = (Room) getIntent().getSerializableExtra(EXTRA_ROOM);
            if (currentRoom != null) {
                displayRoomData();
                setupImageSlider();
                checkUserRoleAndConfigureButtons();
            }
        }
    }

    private void setupImageSlider() {
        List<String> imageList = currentRoom.getImages();
        if (imageList != null && !imageList.isEmpty()) {
            flImageContainer.setVisibility(View.VISIBLE);
            ImageSliderAdapter adapter = new ImageSliderAdapter(imageList);
            vpRoomImages.setAdapter(adapter);

            tvImageCounter.setText("1/" + imageList.size());

            vpRoomImages.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
                @Override
                public void onPageSelected(int position) {
                    super.onPageSelected(position);
                    tvImageCounter.setText((position + 1) + "/" + imageList.size());
                }
            });
        } else {
            flImageContainer.setVisibility(View.GONE);
        }
    }

    private void displayRoomData() {
        tvDetailRoomName.setText(currentRoom.getName() != null ? currentRoom.getName() : "Phòng trọ");
        tvDetailLocation.setText(currentRoom.getLocation() != null ? currentRoom.getLocation() : "Chưa có vị trí");

        String area = currentRoom.getArea() != null ? currentRoom.getArea() : "0";
        if (!area.contains("m²")) area += " m²";
        tvDetailArea.setText(area);

        String price = currentRoom.getPrice() != null ? currentRoom.getPrice() : "0";
        if (!price.contains("đ")) price += "đ/tháng";
        tvDetailPrice.setText(price);

        int currentCount = currentRoom.getCurrentOccupantCount();
        int maxCount = currentRoom.getMaxOccupants();
        tvDetailOccupancy.setText(currentCount + "/" + maxCount + " người");

        String status = currentRoom.getStatus() != null ? currentRoom.getStatus() : "Còn trống";
        String statusLower = status.toLowerCase();

        if (statusLower.contains("đủ") || currentRoom.isFull()) {
            tvDetailStatus.setText("Đã đủ người");
            tvDetailStatus.setTextColor(Color.parseColor("#C74444"));
            cardStatusBadge.setCardBackgroundColor(Color.parseColor("#FCECEC"));
        } else if (statusLower.contains("thuê") || statusLower.contains("occupied")) {
            tvDetailStatus.setText("Đang thuê");
            tvDetailStatus.setTextColor(Color.parseColor("#2563A6"));
            cardStatusBadge.setCardBackgroundColor(Color.parseColor("#EAF1FC"));
        } else if (statusLower.contains("trì") || statusLower.contains("maintenance")) {
            tvDetailStatus.setText("Bảo trì");
            tvDetailStatus.setTextColor(Color.parseColor("#B7791F"));
            cardStatusBadge.setCardBackgroundColor(Color.parseColor("#FFF3DF"));
        } else {
            tvDetailStatus.setText("Còn trống");
            tvDetailStatus.setTextColor(Color.parseColor("#148369"));
            cardStatusBadge.setCardBackgroundColor(Color.parseColor("#E3F5ED"));
        }

        if (currentRoom.getLandlordName() != null && !currentRoom.getLandlordName().trim().isEmpty()) {
            tvDetailLandlordName.setText(currentRoom.getLandlordName());
        } else {
            tvDetailLandlordName.setText("Chủ trọ");
        }

        if (currentRoom.getLandlordPhone() != null && !currentRoom.getLandlordPhone().trim().isEmpty()) {
            tvDetailLandlordPhone.setText(currentRoom.getLandlordPhone());
        } else {
            tvDetailLandlordPhone.setText("---");
        }

        if (currentRoom.getTenantName() != null && !currentRoom.getTenantName().trim().isEmpty()) {
            tvDetailTenantName.setText(currentRoom.getTenantName());
        } else {
            tvDetailTenantName.setText("Chưa có người thuê");
        }

        if (currentRoom.getTenantPhone() != null && !currentRoom.getTenantPhone().trim().isEmpty()) {
            tvDetailTenantPhone.setText(currentRoom.getTenantPhone());
        } else {
            tvDetailTenantPhone.setText("---");
        }

        if (containerDetailOccupants != null && tvOccupantsTitle != null) {
            containerDetailOccupants.removeAllViews();
            List<String> occupants = currentRoom.getOccupants();

            if (occupants != null && !occupants.isEmpty()) {
                tvOccupantsTitle.setText("Người ở cùng (" + occupants.size() + " người)");
                for (int i = 0; i < occupants.size(); i++) {
                    TextView tvName = new TextView(this);
                    tvName.setText((i + 1) + ". " + occupants.get(i));
                    tvName.setTextSize(14);
                    tvName.setTextColor(Color.parseColor("#14344B"));
                    tvName.setPadding(0, 8, 0, 8);
                    containerDetailOccupants.addView(tvName);
                }
            } else {
                tvOccupantsTitle.setText("Người ở cùng (0 người)");
                TextView tvEmpty = new TextView(this);
                tvEmpty.setText("Chưa có người ở cùng");
                tvEmpty.setTextSize(14);
                tvEmpty.setTextColor(Color.parseColor("#718096"));
                containerDetailOccupants.addView(tvEmpty);
            }
        }
    }

    private void setupListeners() {
        btnBack.setOnClickListener(v -> finish());
        btnEditRoomBottom.setOnClickListener(v -> openEditScreen());

        if (btnRentRoomBottom != null) {
            btnRentRoomBottom.setOnClickListener(v -> openRentBottomSheet());
        }

        if (btnCancelRentRoom != null) {
            btnCancelRentRoom.setOnClickListener(v -> confirmCancelRent());
        }

        btnCallLandlord.setOnClickListener(v -> {
            if (currentRoom != null && currentRoom.getLandlordPhone() != null && !currentRoom.getLandlordPhone().trim().isEmpty()) {
                Intent callIntent = new Intent(Intent.ACTION_DIAL);
                callIntent.setData(Uri.parse("tel:" + currentRoom.getLandlordPhone()));
                startActivity(callIntent);
            } else {
                Toast.makeText(this, "Chưa có số điện thoại chủ trọ", Toast.LENGTH_SHORT).show();
            }
        });

        btnCallTenant.setOnClickListener(v -> {
            if (currentRoom != null && currentRoom.getTenantPhone() != null && !currentRoom.getTenantPhone().trim().isEmpty()) {
                Intent callIntent = new Intent(Intent.ACTION_DIAL);
                callIntent.setData(Uri.parse("tel:" + currentRoom.getTenantPhone()));
                startActivity(callIntent);
            } else {
                Toast.makeText(this, "Chưa có số điện thoại người thuê", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void openRentBottomSheet() {
        if (currentRoom == null) return;
        RentRoomBottomSheetDialog dialog = RentRoomBottomSheetDialog.newInstance(currentRoom);
        dialog.setOnRentSuccessListener(updatedRoom -> {
            currentRoom = updatedRoom;
            displayRoomData();
            checkUserRoleAndConfigureButtons();
        });
        dialog.show(getSupportFragmentManager(), "RentRoomBottomSheetDialog");
    }

    private void confirmCancelRent() {
        if (currentRoom == null || currentRoom.getId() == null) return;

        new AlertDialog.Builder(this)
                .setTitle("Hủy thuê phòng")
                .setMessage("Bạn có chắc chắn muốn hủy thuê " + currentRoom.getName() + " không?\nSau khi hủy, phòng sẽ chuyển về 'Còn trống', hóa đơn liên quan sẽ bị hủy và bạn sẽ không còn nhận thông báo/nhắn tin với chủ trọ cũ.")
                .setPositiveButton("Đồng ý hủy", (dialog, which) -> executeCancelRent())
                .setNegativeButton("Không", null)
                .show();
    }

    private void executeCancelRent() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null || currentRoom == null || currentRoom.getId() == null) return;

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        String roomId = currentRoom.getId();
        String tenantUid = currentUser.getUid();

        Map<String, Object> roomUpdates = new HashMap<>();
        roomUpdates.put("status", "Còn trống");
        roomUpdates.put("tenantId", "");
        roomUpdates.put("tenantName", "");
        roomUpdates.put("tenantPhone", "");
        roomUpdates.put("occupants", new ArrayList<String>());

        db.collection("rooms").document(roomId)
                .update(roomUpdates)
                .addOnSuccessListener(aVoid -> {
                    db.collection("rental_requests")
                            .whereEqualTo("roomId", roomId)
                            .whereEqualTo("tenantId", tenantUid)
                            .whereEqualTo("status", "APPROVED")
                            .get()
                            .addOnSuccessListener(querySnapshot -> {
                                for (DocumentSnapshot doc : querySnapshot) {
                                    db.collection("rental_requests").document(doc.getId())
                                            .update("status", "CANCELLED");
                                }
                            });

                    db.collection("invoices")
                            .whereEqualTo("roomId", roomId)
                            .get()
                            .addOnSuccessListener(invoiceSnapshot -> {
                                for (DocumentSnapshot doc : invoiceSnapshot) {
                                    db.collection("invoices").document(doc.getId())
                                            .update("status", "CANCELLED");
                                }
                            });

                    Toast.makeText(this, "Đã hủy thuê phòng và hóa đơn liên quan thành công!", Toast.LENGTH_LONG).show();
                    finish();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Lỗi khi hủy phòng: " + e.getMessage(), Toast.LENGTH_SHORT).show()
                );
    }

    private void confirmCancelPendingRequest(String tenantUid) {
        if (currentRoom == null || currentRoom.getId() == null) return;

        new AlertDialog.Builder(this)
                .setTitle("Hủy yêu cầu thuê phòng")
                .setMessage("Bạn có chắc muốn hủy yêu cầu thuê " + currentRoom.getName() + " không?")
                .setPositiveButton("Đồng ý hủy", (dialog, which) -> executeCancelPendingRequest(tenantUid))
                .setNegativeButton("Không", null)
                .show();
    }

    private void executeCancelPendingRequest(String tenantUid) {
        if (currentRoom == null || currentRoom.getId() == null) return;

        btnRentRoomBottom.setEnabled(false);
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        db.collection("rental_requests")
                .whereEqualTo("roomId", currentRoom.getId())
                .whereEqualTo("tenantId", tenantUid)
                .whereEqualTo("status", "PENDING")
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (querySnapshot.isEmpty()) {
                        Toast.makeText(this, "Không tìm thấy yêu cầu đang chờ duyệt!", Toast.LENGTH_SHORT).show();
                        checkPendingRentalRequest(tenantUid);
                        return;
                    }

                    for (DocumentSnapshot doc : querySnapshot.getDocuments()) {
                        doc.getReference().delete();
                    }

                    Toast.makeText(this, "Đã hủy yêu cầu thuê phòng!", Toast.LENGTH_SHORT).show();
                    checkPendingRentalRequest(tenantUid);
                })
                .addOnFailureListener(e -> {
                    btnRentRoomBottom.setEnabled(true);
                    Toast.makeText(this, "Lỗi hủy yêu cầu: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    private void checkUserRoleAndConfigureButtons() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            btnEditRoomBottom.setVisibility(View.GONE);
            btnRentRoomBottom.setVisibility(View.VISIBLE);
            if (btnCancelRentRoom != null) btnCancelRentRoom.setVisibility(View.GONE);
            return;
        }

        FirebaseFirestore.getInstance().collection("users").document(user.getUid())
                .get()
                .addOnSuccessListener(doc -> {
                    String role = doc.getString("role");
                    boolean isLandlord = role != null && (role.equalsIgnoreCase("LANDLORD")
                            || role.equalsIgnoreCase("CHỦ TRỌ")
                            || role.toLowerCase().contains("chủ"));

                    String status = currentRoom != null && currentRoom.getStatus() != null ? currentRoom.getStatus().toLowerCase() : "";
                    boolean isRented = status.contains("thuê") || status.contains("occupied") || (currentRoom != null && currentRoom.isFull());
                    boolean isMyRoom = currentRoom != null && user.getUid().equals(currentRoom.getTenantId());

                    if (isLandlord) {
                        btnEditRoomBottom.setVisibility(View.VISIBLE);
                        btnRentRoomBottom.setVisibility(View.GONE);
                        if (btnCancelRentRoom != null) btnCancelRentRoom.setVisibility(View.GONE);
                    } else {
                        btnEditRoomBottom.setVisibility(View.GONE);
                        if (isMyRoom) {
                            btnRentRoomBottom.setVisibility(View.GONE);
                            if (btnCancelRentRoom != null) btnCancelRentRoom.setVisibility(View.VISIBLE);
                        } else if (!isRented) {
                            if (btnCancelRentRoom != null) btnCancelRentRoom.setVisibility(View.GONE);
                            checkPendingRentalRequest(user.getUid());
                        } else {
                            btnRentRoomBottom.setVisibility(View.GONE);
                            if (btnCancelRentRoom != null) btnCancelRentRoom.setVisibility(View.GONE);
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    btnEditRoomBottom.setVisibility(View.GONE);
                    btnRentRoomBottom.setVisibility(View.VISIBLE);
                    if (btnCancelRentRoom != null) btnCancelRentRoom.setVisibility(View.GONE);
                });
    }

    private void checkPendingRentalRequest(String tenantUid) {
        if (currentRoom == null || currentRoom.getId() == null) {
            btnRentRoomBottom.setText("Gửi yêu cầu thuê phòng");
            btnRentRoomBottom.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#148369")));
            btnRentRoomBottom.setEnabled(true);
            btnRentRoomBottom.setOnClickListener(v -> openRentBottomSheet());
            btnRentRoomBottom.setVisibility(View.VISIBLE);
            return;
        }

        FirebaseFirestore.getInstance().collection("rental_requests")
                .whereEqualTo("roomId", currentRoom.getId())
                .whereEqualTo("tenantId", tenantUid)
                .whereEqualTo("status", "PENDING")
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (!querySnapshot.isEmpty()) {
                        btnRentRoomBottom.setText("⏳ Hủy yêu cầu (Đang chờ duyệt)");
                        btnRentRoomBottom.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#D97706")));
                        btnRentRoomBottom.setEnabled(true);
                        btnRentRoomBottom.setOnClickListener(v -> confirmCancelPendingRequest(tenantUid));
                        btnRentRoomBottom.setVisibility(View.VISIBLE);
                    } else {
                        btnRentRoomBottom.setText("Gửi yêu cầu thuê phòng");
                        btnRentRoomBottom.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#148369")));
                        btnRentRoomBottom.setEnabled(true);
                        btnRentRoomBottom.setOnClickListener(v -> openRentBottomSheet());
                        btnRentRoomBottom.setVisibility(View.VISIBLE);
                    }
                })
                .addOnFailureListener(e -> {
                    btnRentRoomBottom.setText("Gửi yêu cầu thuê phòng");
                    btnRentRoomBottom.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#148369")));
                    btnRentRoomBottom.setEnabled(true);
                    btnRentRoomBottom.setOnClickListener(v -> openRentBottomSheet());
                    btnRentRoomBottom.setVisibility(View.VISIBLE);
                });
    }

    private void openEditScreen() {
        Intent intent = new Intent(RoomDetailActivity.this, AddEditRoomActivity.class);
        intent.putExtra(AddEditRoomActivity.EXTRA_ROOM, currentRoom);
        startActivity(intent);
        finish();
    }

    private static class ImageSliderAdapter extends RecyclerView.Adapter<ImageSliderAdapter.ViewHolder> {
        private final List<String> images;

        ImageSliderAdapter(List<String> images) { this.images = images; }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ImageView imageView = new ImageView(parent.getContext());
            imageView.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            imageView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            return new ViewHolder(imageView);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            Glide.with(holder.itemView.getContext())
                    .load(images.get(position))
                    .centerCrop()
                    .into(holder.imageView);
        }

        @Override
        public int getItemCount() { return images != null ? images.size() : 0; }

        static class ViewHolder extends RecyclerView.ViewHolder {
            ImageView imageView;
            ViewHolder(@NonNull ImageView itemView) {
                super(itemView);
                this.imageView = itemView;
            }
        }
    }
}