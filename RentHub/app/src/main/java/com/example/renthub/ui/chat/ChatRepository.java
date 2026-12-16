package com.example.renthub.ui.chat;

import com.example.renthub.ui.room.Room;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ChatRepository {

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    public Task<DocumentSnapshot> getProfile(String uid) {
        return db.collection("users").document(uid).get();
    }

    public ListenerRegistration watchRooms(
            String uid,
            boolean landlord,
            EventListener<QuerySnapshot> listener
    ) {
        String field = landlord ? "landlordId" : "tenantId";

        return db.collection("rooms")
                .whereEqualTo(field, uid)
                .addSnapshotListener(listener);
    }

    public ListenerRegistration watchMessages(
            Room room,
            EventListener<QuerySnapshot> listener
    ) {
        return db.collection("chat_messages")
                .whereEqualTo("roomId", room.getId())
                .whereEqualTo("landlordId", room.getLandlordId())
                .whereEqualTo("tenantId", room.getTenantId())
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limitToLast(100)
                .addSnapshotListener(MetadataChanges.INCLUDE, listener);
    }

    public ListenerRegistration watchUnread(
            String uid,
            EventListener<QuerySnapshot> listener
    ) {
        return db.collection("chat_messages")
                .whereEqualTo("receiverId", uid)
                .whereEqualTo("read", false)
                .limit(1)
                .addSnapshotListener(listener);
    }

    public Task<Void> send(Room room, String senderId, String text) {
        String receiverId = senderId.equals(room.getLandlordId())
                ? room.getTenantId()
                : room.getLandlordId();

        Map<String, Object> data = new HashMap<>();
        data.put("roomId", room.getId());
        data.put("landlordId", room.getLandlordId());
        data.put("tenantId", room.getTenantId());
        data.put("senderId", senderId);
        data.put("receiverId", receiverId);
        data.put("text", text);
        data.put("createdAt", FieldValue.serverTimestamp());
        data.put("read", false);
        data.put("readAt", null);

        return db.collection("chat_messages").document().set(data);
    }

    public Task<Void> markRead(List<DocumentSnapshot> messages) {
        WriteBatch batch = db.batch();

        for (DocumentSnapshot document : messages) {
            batch.update(
                    document.getReference(),
                    "read", true,
                    "readAt", FieldValue.serverTimestamp()
            );
        }

        return batch.commit();
    }
}