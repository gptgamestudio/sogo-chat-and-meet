const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function googleContext(uid, extraClaims = {}) {
  const { firebase: extraFirebase, ...restClaims } = extraClaims;
  return testEnv.authenticatedContext(uid, {
    ...restClaims,
    firebase: {
      sign_in_provider: "google.com",
      ...(extraFirebase || {}),
    },
  });
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

// 1. Unauthenticated tests
test("Unauthenticated: cannot read or write users", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").get());
  await assertFails(unauthDb.collection("users").doc("user1").set({
    userId: "user1",
    displayName: "Test",
    age: 25,
    gender: "Female",
    country: "Philippines",
    createdAt: new Date(),
    updatedAt: new Date(),
  }));
});

// 2. User Profile tests
test("User: can create and update own profile with valid data", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const now = new Date();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    displayName: "Alice Santos",
    age: 26,
    gender: "Female",
    country: "Philippines",
    city: "Manila",
    aboutMe: "Loves travel, coffee and deep talks.",
    interests: ["Travel", "Coffee", "Music"],
    isOnline: true,
    lastActive: now,
    createdAt: now,
    updatedAt: now,
  }));

  // Update own profile
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).update({
    aboutMe: "Updated bio!",
    updatedAt: new Date(),
  }));
});

test("User: cannot create profile under age 18", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const now = new Date();
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    displayName: "Underage",
    age: 17,
    gender: "Female",
    country: "Philippines",
    createdAt: now,
    updatedAt: now,
  }));
});

test("User: cannot escalate privileges or set role to admin", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const now = new Date();
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    displayName: "Alice Admin",
    age: 25,
    gender: "Female",
    country: "Philippines",
    role: "admin", // Client cannot grant admin role
    createdAt: now,
    updatedAt: now,
  }));
});

test("User: cannot modify another user's profile", async () => {
  // Seed Alice's profile
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const now = new Date();
    await context.firestore().collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      age: 24,
      gender: "Female",
      country: "Philippines",
      createdAt: now,
      updatedAt: now,
    });
  });

  const bobDb = googleContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({
    displayName: "Hacked by Bob",
    updatedAt: new Date(),
  }));
});

// 3. User Presence Tests
test("User Presence: owner can update presence, others cannot modify", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const now = new Date();
  await assertSucceeds(aliceDb.collection("user_presence").doc(ALICE_UID).set({
    userId: ALICE_UID,
    isOnline: true,
    lastSeen: now,
    updatedAt: now,
  }));

  const bobDb = googleContext(BOB_UID).firestore();
  // Bob can view Alice's presence
  await assertSucceeds(bobDb.collection("user_presence").doc(ALICE_UID).get());
  // Bob cannot modify Alice's presence
  await assertFails(bobDb.collection("user_presence").doc(ALICE_UID).update({
    isOnline: false,
    updatedAt: new Date(),
  }));
});

// 4. Conversations & Messages tests
test("Conversation: participants can access their private conversation", async () => {
  const now = new Date();
  const convId = "conv_alice_bob";
  const aliceDb = googleContext(ALICE_UID).firestore();

  await assertSucceeds(aliceDb.collection("conversations").doc(convId).set({
    conversationId: convId,
    participantUids: [ALICE_UID, BOB_UID],
    lastMessage: "Hello Bob!",
    lastMessageSenderId: ALICE_UID,
    lastMessageTimestamp: now,
    createdAt: now,
    updatedAt: now,
  }));

  const bobDb = googleContext(BOB_UID).firestore();
  await assertSucceeds(bobDb.collection("conversations").doc(convId).get());

  // Third party Charlie cannot read it
  const charlieDb = googleContext(CHARLIE_UID).firestore();
  await assertFails(charlieDb.collection("conversations").doc(convId).get());
});

test("Conversation: distinct participants enforcement ([Alice, Bob] succeeds, [Alice, Alice], 1 participant, 3 participants fail)", async () => {
  const now = new Date();
  const aliceDb = googleContext(ALICE_UID).firestore();

  // 1. [Alice, Bob] must succeed
  const validConvId = "conv_distinct_valid";
  await assertSucceeds(aliceDb.collection("conversations").doc(validConvId).set({
    conversationId: validConvId,
    participantUids: [ALICE_UID, BOB_UID],
    lastMessage: "Hello!",
    lastMessageSenderId: ALICE_UID,
    lastMessageTimestamp: now,
    createdAt: now,
    updatedAt: now,
  }));

  // 2. [Alice, Alice] (duplicate participant) must fail
  const duplicateConvId = "conv_duplicate_alice";
  await assertFails(aliceDb.collection("conversations").doc(duplicateConvId).set({
    conversationId: duplicateConvId,
    participantUids: [ALICE_UID, ALICE_UID],
    lastMessage: "Talking to myself",
    lastMessageSenderId: ALICE_UID,
    lastMessageTimestamp: now,
    createdAt: now,
    updatedAt: now,
  }));

  // 3. List with one participant must fail
  const singleConvId = "conv_single_participant";
  await assertFails(aliceDb.collection("conversations").doc(singleConvId).set({
    conversationId: singleConvId,
    participantUids: [ALICE_UID],
    lastMessage: "Solo",
    lastMessageSenderId: ALICE_UID,
    lastMessageTimestamp: now,
    createdAt: now,
    updatedAt: now,
  }));

  // 4. List with three participants must fail
  const trioConvId = "conv_three_participants";
  await assertFails(aliceDb.collection("conversations").doc(trioConvId).set({
    conversationId: trioConvId,
    participantUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    lastMessage: "Group chat attempt",
    lastMessageSenderId: ALICE_UID,
    lastMessageTimestamp: now,
    createdAt: now,
    updatedAt: now,
  }));
});

test("Messages: non-participant cannot read or send messages", async () => {
  const now = new Date();
  const convId = "conv_alice_bob";
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("conversations").doc(convId).set({
      conversationId: convId,
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = googleContext(ALICE_UID).firestore();
  await assertSucceeds(aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg1").set({
    messageId: "msg1",
    conversationId: convId,
    senderId: ALICE_UID,
    receiverId: BOB_UID,
    participantUids: [ALICE_UID, BOB_UID],
    content: "Hi Bob!",
    type: "TEXT",
    isRead: false,
    createdAt: now,
  }));

  const charlieDb = googleContext(CHARLIE_UID).firestore();
  await assertFails(charlieDb.collection("conversations").doc(convId).collection("messages").doc("msg1").get());
  await assertFails(charlieDb.collection("conversations").doc(convId).collection("messages").doc("msg2").set({
    messageId: "msg2",
    conversationId: convId,
    senderId: CHARLIE_UID,
    receiverId: BOB_UID,
    participantUids: [ALICE_UID, BOB_UID],
    content: "Intruder message",
    type: "TEXT",
    createdAt: now,
  }));
});

test("Messages: forged receiverId must fail", async () => {
  const now = new Date();
  const convId = "conv_alice_bob";
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("conversations").doc(convId).set({
      conversationId: convId,
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = googleContext(ALICE_UID).firestore();
  // Alice tries to send message with Charlie as receiver in Alice-Bob conversation
  await assertFails(aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_forged_rcv").set({
    messageId: "msg_forged_rcv",
    conversationId: convId,
    senderId: ALICE_UID,
    receiverId: CHARLIE_UID, // Forged receiver
    participantUids: [ALICE_UID, BOB_UID],
    content: "Forged recipient test",
    type: "TEXT",
    isRead: false,
    createdAt: now,
  }));

  // Alice tries to set herself as receiver (receiverId == senderId)
  await assertFails(aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_self_rcv").set({
    messageId: "msg_self_rcv",
    conversationId: convId,
    senderId: ALICE_UID,
    receiverId: ALICE_UID, // Invalid receiverId
    participantUids: [ALICE_UID, BOB_UID],
    content: "Self recipient test",
    type: "TEXT",
    isRead: false,
    createdAt: now,
  }));
});

test("Messages: mismatched participantUids must fail", async () => {
  const now = new Date();
  const convId = "conv_alice_bob";
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("conversations").doc(convId).set({
      conversationId: convId,
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = googleContext(ALICE_UID).firestore();
  // Alice tries to supply participantUids that don't match the parent conversation
  await assertFails(aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_mismatched_parts").set({
    messageId: "msg_mismatched_parts",
    conversationId: convId,
    senderId: ALICE_UID,
    receiverId: BOB_UID,
    participantUids: [ALICE_UID, CHARLIE_UID], // Does not match parent conversation [ALICE_UID, BOB_UID]
    content: "Mismatched participants test",
    type: "TEXT",
    isRead: false,
    createdAt: now,
  }));
});

test("Messages: read receipt authorization - only receiver can mark as read, sender and wrong participant must fail", async () => {
  const now = new Date();
  const convId = "conv_alice_bob";
  const msgId = "msg_read_receipt_test";
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("conversations").doc(convId).set({
      conversationId: convId,
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    });
    await context.firestore().collection("conversations").doc(convId).collection("messages").doc(msgId).set({
      messageId: msgId,
      conversationId: convId,
      senderId: ALICE_UID,
      receiverId: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      content: "Unread message",
      type: "TEXT",
      isRead: false,
      createdAt: now,
    });
  });

  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const charlieDb = googleContext(CHARLIE_UID).firestore();

  // 1. Sender (Alice) trying to mark her own message as read must FAIL
  await assertFails(aliceDb.collection("conversations").doc(convId).collection("messages").doc(msgId).update({
    isRead: true,
  }));

  // 2. Third-party (Charlie) trying to update read receipt must FAIL
  await assertFails(charlieDb.collection("conversations").doc(convId).collection("messages").doc(msgId).update({
    isRead: true,
  }));

  // 3. Actual receiver (Bob) marking as read must SUCCEED
  await assertSucceeds(bobDb.collection("conversations").doc(convId).collection("messages").doc(msgId).update({
    isRead: true,
  }));

  // 4. Once read, toggling back to false must FAIL
  await assertFails(bobDb.collection("conversations").doc(convId).collection("messages").doc(msgId).update({
    isRead: false,
  }));
});

test("Messages: reading, listing, updating, and sending must fail when either participant has blocked the other, and restore after unblock", async () => {
  const now = new Date();
  const convId = "conv_alice_bob";
  const blockId = `block_${BOB_UID}_${ALICE_UID}`;
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("conversations").doc(convId).set({
      conversationId: convId,
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("conversations").doc(convId).collection("messages").doc("msg_existing").set({
      messageId: "msg_existing",
      conversationId: convId,
      senderId: ALICE_UID,
      receiverId: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      content: "Prior message before block",
      type: "TEXT",
      isRead: false,
      createdAt: now,
    });
    // Bob blocks Alice
    await db.collection("user_blocks").doc(blockId).set({
      blockId,
      blockerId: BOB_UID,
      blockedId: ALICE_UID,
      createdAt: now,
    });
  });

  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();

  // Neither participant can list or read messages while blocked
  await assertFails(
    aliceDb.collection("conversations").doc(convId).collection("messages")
      .where("participantUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages")
      .where("participantUids", "array-contains", BOB_UID).get()
  );
  await assertFails(bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_existing").get());

  // Receiver Bob cannot mark blocked sender's message as read while blocked
  await assertFails(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_existing").update({
      isRead: true,
    })
  );

  // Alice cannot send message to Bob because Bob blocked Alice
  await assertFails(aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_blocked_alice").set({
    messageId: "msg_blocked_alice",
    conversationId: convId,
    senderId: ALICE_UID,
    receiverId: BOB_UID,
    participantUids: [ALICE_UID, BOB_UID],
    content: "Can you hear me?",
    type: "TEXT",
    isRead: false,
    createdAt: now,
  }));

  // Bob cannot send message to Alice while the block is active
  await assertFails(bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_blocked_bob").set({
    messageId: "msg_blocked_bob",
    conversationId: convId,
    senderId: BOB_UID,
    receiverId: ALICE_UID,
    participantUids: [ALICE_UID, BOB_UID],
    content: "Attempting to message blocked user",
    type: "TEXT",
    isRead: false,
    createdAt: now,
  }));

  // Bob unblocks Alice -> messaging and listing resume cleanly
  await assertSucceeds(bobDb.collection("user_blocks").doc(blockId).delete());
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages")
      .where("participantUids", "array-contains", BOB_UID).get()
  );
  await assertSucceeds(aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_after_unblock").set({
    messageId: "msg_after_unblock",
    conversationId: convId,
    senderId: ALICE_UID,
    receiverId: BOB_UID,
    participantUids: [ALICE_UID, BOB_UID],
    content: "Glad we reconnected!",
    type: "TEXT",
    isRead: false,
    createdAt: now,
  }));
});

// 5. Blocks, Reports & Notifications
test("Block: user can block another member and list own blocks, cannot self-block or spoof blockId", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const now = new Date();
  await assertFails(aliceDb.collection("user_blocks").doc(`block_${ALICE_UID}_${ALICE_UID}`).set({
    blockId: `block_${ALICE_UID}_${ALICE_UID}`,
    blockerId: ALICE_UID,
    blockedId: ALICE_UID,
    createdAt: now,
  }));

  // Non-canonical blockId must fail
  await assertFails(aliceDb.collection("user_blocks").doc("block1").set({
    blockId: "block1",
    blockerId: ALICE_UID,
    blockedId: BOB_UID,
    createdAt: now,
  }));

  const canonicalBlockId = `block_${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(aliceDb.collection("user_blocks").doc(canonicalBlockId).set({
    blockId: canonicalBlockId,
    blockerId: ALICE_UID,
    blockedId: BOB_UID,
    createdAt: now,
  }));

  // Alice can list her blocks
  await assertSucceeds(aliceDb.collection("user_blocks").where("blockerId", "==", ALICE_UID).get());

  // Charlie (unrelated third party) cannot read the block record
  const charlieDb = googleContext(CHARLIE_UID).firestore();
  await assertFails(charlieDb.collection("user_blocks").doc(canonicalBlockId).get());
});

test("Reports: user can submit a report, but cannot read other users' reports", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const now = new Date();
  await assertSucceeds(aliceDb.collection("user_reports").doc("rep1").set({
    reportId: "rep1",
    reporterId: ALICE_UID,
    reportedId: BOB_UID,
    reason: "Inappropriate behavior",
    details: "Sent offensive text in chat",
    createdAt: now,
  }));

  const bobDb = googleContext(BOB_UID).firestore();
  // Bob cannot read the report filed against him
  await assertFails(bobDb.collection("user_reports").doc("rep1").get());
});

test("Notifications: user can only read and manage their own notifications", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const now = new Date();
  await assertSucceeds(aliceDb.collection("notifications").doc("notif1").set({
    notificationId: "notif1",
    userId: ALICE_UID,
    title: "New Match",
    body: "You have a new match!",
    type: "CHAT_MESSAGE",
    isRead: false,
    createdAt: now,
  }));

  // Bob cannot read Alice's notification
  const bobDb = googleContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("notifications").doc("notif1").get());

  // Alice can mark her notification as read
  await assertSucceeds(aliceDb.collection("notifications").doc("notif1").update({
    isRead: true,
  }));
});

// 6. Security Hardening Regression Tests
test("Conversation: blocked users cannot create conversation or update conversation summary", async () => {
  const now = new Date();
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const blockId = `block_${BOB_UID}_${ALICE_UID}`;
    await context.firestore().collection("user_blocks").doc(blockId).set({
      blockId,
      blockerId: BOB_UID,
      blockedId: ALICE_UID,
      createdAt: now,
    });
  });

  const aliceDb = googleContext(ALICE_UID).firestore();
  const convId = "conv_blocked_creation";
  await assertFails(aliceDb.collection("conversations").doc(convId).set({
    conversationId: convId,
    participantUids: [ALICE_UID, BOB_UID],
    lastMessage: "Trying to chat despite block",
    lastMessageSenderId: ALICE_UID,
    lastMessageTimestamp: now,
    createdAt: now,
    updatedAt: now,
  }));

  // Existing conversation summary cannot be updated while a block exists
  const existingConvId = "conv_existing_before_block";
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("conversations").doc(existingConvId).set({
      conversationId: existingConvId,
      participantUids: [ALICE_UID, BOB_UID],
      lastMessage: "Old message",
      lastMessageSenderId: ALICE_UID,
      lastMessageTimestamp: now,
      createdAt: now,
      updatedAt: now,
    });
  });

  await assertFails(aliceDb.collection("conversations").doc(existingConvId).update({
    lastMessage: "Bypassed update",
    lastMessageSenderId: ALICE_UID,
    lastMessageTimestamp: new Date(),
    updatedAt: new Date(),
  }));
});

test("Conversation: cannot spoof lastMessageSenderId or delete shared conversation", async () => {
  const now = new Date();
  const convId = "conv_alice_bob_integrity";
  const aliceDb = googleContext(ALICE_UID).firestore();

  // Spoofing lastMessageSenderId as BOB_UID on create must fail
  await assertFails(aliceDb.collection("conversations").doc(convId).set({
    conversationId: convId,
    participantUids: [ALICE_UID, BOB_UID],
    lastMessage: "Spoofed message",
    lastMessageSenderId: BOB_UID,
    lastMessageTimestamp: now,
    createdAt: now,
    updatedAt: now,
  }));

  // Valid create succeeds
  await assertSucceeds(aliceDb.collection("conversations").doc(convId).set({
    conversationId: convId,
    participantUids: [ALICE_UID, BOB_UID],
    lastMessage: "Hello",
    lastMessageSenderId: ALICE_UID,
    lastMessageTimestamp: now,
    createdAt: now,
    updatedAt: now,
  }));

  // Spoofing lastMessageSenderId on update must fail
  await assertFails(aliceDb.collection("conversations").doc(convId).update({
    lastMessage: "Forged sender",
    lastMessageSenderId: BOB_UID,
    lastMessageTimestamp: new Date(),
    updatedAt: new Date(),
  }));

  // Unilateral conversation deletion must fail
  await assertFails(aliceDb.collection("conversations").doc(convId).delete());
});

test("Messages: sender cannot create message pre-marked as isRead=true", async () => {
  const now = new Date();
  const convId = "conv_alice_bob";
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("conversations").doc(convId).set({
      conversationId: convId,
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = googleContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_preread").set({
    messageId: "msg_preread",
    conversationId: convId,
    senderId: ALICE_UID,
    receiverId: BOB_UID,
    participantUids: [ALICE_UID, BOB_UID],
    content: "Spoofed read status",
    type: "TEXT",
    isRead: true,
    createdAt: now,
  }));
});

test("Block: blocker can re-block (update), blocked user cannot delete block", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const blockId = `block_${ALICE_UID}_${BOB_UID}`;
  const now = new Date();

  await assertSucceeds(aliceDb.collection("user_blocks").doc(blockId).set({
    blockId,
    blockerId: ALICE_UID,
    blockedId: BOB_UID,
    createdAt: now,
  }));

  // Re-blocking updates createdAt validly
  await assertSucceeds(aliceDb.collection("user_blocks").doc(blockId).set({
    blockId,
    blockerId: ALICE_UID,
    blockedId: BOB_UID,
    createdAt: new Date(),
  }));

  // Blocked user Bob can read the block affecting him, but cannot delete it
  await assertSucceeds(bobDb.collection("user_blocks").doc(blockId).get());
  await assertFails(bobDb.collection("user_blocks").doc(blockId).delete());
});

test("Reports: self-reporting, status tampering, update, and delete are denied", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const now = new Date();

  // Self-reporting denied
  await assertFails(aliceDb.collection("user_reports").doc("rep_self").set({
    reportId: "rep_self",
    reporterId: ALICE_UID,
    reportedId: ALICE_UID,
    reason: "Self report test",
    status: "PENDING",
    createdAt: now,
  }));

  // Client cannot forge REVIEWED or DISMISSED status on creation
  await assertFails(aliceDb.collection("user_reports").doc("rep_tamper").set({
    reportId: "rep_tamper",
    reporterId: ALICE_UID,
    reportedId: BOB_UID,
    reason: "Spam",
    status: "REVIEWED",
    createdAt: now,
  }));

  // Valid PENDING report succeeds
  await assertSucceeds(aliceDb.collection("user_reports").doc("rep_valid").set({
    reportId: "rep_valid",
    reporterId: ALICE_UID,
    reportedId: BOB_UID,
    reason: "Harassment",
    status: "PENDING",
    createdAt: now,
  }));

  // Reporter cannot update or delete an immutable report
  await assertFails(aliceDb.collection("user_reports").doc("rep_valid").update({
    reason: "Changed reason",
  }));
  await assertFails(aliceDb.collection("user_reports").doc("rep_valid").delete());
});

test("Notifications: cannot spoof for another user, pre-mark isRead, or alter body on update", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const now = new Date();

  // Cannot create notification targeting Bob
  await assertFails(aliceDb.collection("notifications").doc("notif_spoof").set({
    notificationId: "notif_spoof",
    userId: BOB_UID,
    title: "Fake System Alert",
    body: "You won a prize",
    type: "SYSTEM",
    isRead: false,
    createdAt: now,
  }));

  // Cannot create pre-read notification
  await assertFails(aliceDb.collection("notifications").doc("notif_preread").set({
    notificationId: "notif_preread",
    userId: ALICE_UID,
    title: "Test",
    body: "Test body",
    type: "SYSTEM",
    isRead: true,
    createdAt: now,
  }));

  // Valid create, then disallowed body tamper on update
  await assertSucceeds(aliceDb.collection("notifications").doc("notif_own").set({
    notificationId: "notif_own",
    userId: ALICE_UID,
    title: "Welcome",
    body: "Welcome to SOGO",
    type: "SYSTEM",
    isRead: false,
    createdAt: now,
  }));

  await assertFails(aliceDb.collection("notifications").doc("notif_own").update({
    body: "Tampered text",
    isRead: true,
  }));
});

// 7. Friend Requests & Free Video Call Signaling Rules
test("FriendRequests: requester can send, recipient can accept, requester cannot self-accept, blocked/third-party fail", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const charlieDb = googleContext(CHARLIE_UID).firestore();
  const now = new Date();
  const reqId = `fr_${ALICE_UID}_${BOB_UID}`;

  // Cannot pre-seed ACCEPTED status on creation
  await assertFails(aliceDb.collection("friend_requests").doc(reqId).set({
    requestId: reqId,
    requesterId: ALICE_UID,
    recipientId: BOB_UID,
    participantUids: [ALICE_UID, BOB_UID],
    status: "ACCEPTED",
    createdAt: now,
    updatedAt: now,
  }));

  // Valid PENDING request succeeds
  await assertSucceeds(aliceDb.collection("friend_requests").doc(reqId).set({
    requestId: reqId,
    requesterId: ALICE_UID,
    recipientId: BOB_UID,
    participantUids: [ALICE_UID, BOB_UID],
    status: "PENDING",
    createdAt: now,
    updatedAt: now,
  }));

  // Requester Alice cannot approve her own sent request
  await assertFails(aliceDb.collection("friend_requests").doc(reqId).update({
    status: "ACCEPTED",
    updatedAt: new Date(),
  }));

  // Third-party Charlie cannot read or accept
  await assertFails(charlieDb.collection("friend_requests").doc(reqId).get());
  await assertFails(charlieDb.collection("friend_requests").doc(reqId).update({
    status: "ACCEPTED",
    updatedAt: new Date(),
  }));

  // Recipient Bob can accept
  await assertSucceeds(bobDb.collection("friend_requests").doc(reqId).update({
    status: "ACCEPTED",
    updatedAt: new Date(),
  }));

  // Either participant can unfriend/delete
  await assertSucceeds(aliceDb.collection("friend_requests").doc(reqId).delete());
});

test("CallSessions & Candidates: participants can signal free video calls, blocked & terminal state bypasses fail", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const charlieDb = googleContext(CHARLIE_UID).firestore();
  const now = new Date();
  const callId = "call_alice_bob_1";

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      age: 27,
      gender: "Male",
      country: "Philippines",
      accountStatus: "ACTIVE",
      directCallsEnabled: true,
      callPermission: "EVERYONE",
      createdAt: now,
      updatedAt: now,
    });
  });

  // Alice starts a free live video call with Bob
  await assertSucceeds(aliceDb.collection("call_sessions").doc(callId).set({
    callId,
    callerId: ALICE_UID,
    callerName: "Alice",
    calleeId: BOB_UID,
    calleeName: "Bob",
    participantUids: [ALICE_UID, BOB_UID],
    callType: "VIDEO",
    status: "RINGING",
    offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
    createdAt: now,
    updatedAt: now,
  }));

  // Third party Charlie cannot read or join the call
  await assertFails(charlieDb.collection("call_sessions").doc(callId).get());
  await assertFails(charlieDb.collection("call_sessions").doc(callId).collection("candidates").doc("c_charlie").set({
    candidateId: "c_charlie",
    senderId: CHARLIE_UID,
    participantUids: [ALICE_UID, BOB_UID],
    sdpMid: "0",
    sdpMLineIndex: 0,
    candidate: "candidate:fake",
    createdAt: new Date(),
  }));

  // Alice exchanges an ICE candidate
  await assertSucceeds(aliceDb.collection("call_sessions").doc(callId).collection("candidates").doc("cand_1").set({
    candidateId: "cand_1",
    senderId: ALICE_UID,
    participantUids: [ALICE_UID, BOB_UID],
    sdpMid: "0",
    sdpMLineIndex: 0,
    candidate: "candidate:1 1 UDP 2122252543 192.168.1.2 50000 typ host",
    createdAt: new Date(),
  }));

  // Caller cannot DECLINE or ANSWER their own outgoing call
  await assertFails(aliceDb.collection("call_sessions").doc(callId).update({
    status: "DECLINED",
    updatedAt: new Date(),
  }));
  await assertFails(aliceDb.collection("call_sessions").doc(callId).update({
    status: "ANSWERED",
    answerSdp: "forged",
    updatedAt: new Date(),
  }));

  // Bob answers with answerSdp
  await assertSucceeds(bobDb.collection("call_sessions").doc(callId).update({
    status: "ANSWERED",
    answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
    updatedAt: new Date(),
  }));

  // Either participant can initiate a sequential ICE restart offer while ANSWERED, and the peer can answer
  await assertSucceeds(aliceDb.collection("call_sessions").doc(callId).update({
    renegotiationOfferSdp: "v=0\r\no=- 789 3 IN IP4 127.0.0.1\r\n",
    renegotiationAnswerSdp: null,
    renegotiationByUid: ALICE_UID,
    renegotiationSeq: 1,
    updatedAt: new Date(),
  }));

  // Forged renegotiationByUid or skipping sequence number is rejected
  await assertFails(bobDb.collection("call_sessions").doc(callId).update({
    renegotiationOfferSdp: "v=0\r\no=- 999 4 IN IP4 127.0.0.1\r\n",
    renegotiationAnswerSdp: null,
    renegotiationByUid: ALICE_UID,
    renegotiationSeq: 2,
    updatedAt: new Date(),
  }));

  // Peer Bob can answer Alice's ICE restart offer
  await assertSucceeds(bobDb.collection("call_sessions").doc(callId).update({
    renegotiationAnswerSdp: "v=0\r\no=- 790 3 IN IP4 127.0.0.1\r\n",
    updatedAt: new Date(),
  }));

  // Cannot decline an already ANSWERED call
  await assertFails(bobDb.collection("call_sessions").doc(callId).update({
    status: "DECLINED",
    updatedAt: new Date(),
  }));

  // ICE candidates cannot be mutated in-place after creation
  await assertFails(aliceDb.collection("call_sessions").doc(callId).collection("candidates").doc("cand_1").update({
    candidate: "tampered_candidate",
  }));

  // Ending the call sets ENDED (terminal lock)
  await assertSucceeds(aliceDb.collection("call_sessions").doc(callId).update({
    status: "ENDED",
    updatedAt: new Date(),
  }));

  // Cannot add new ICE candidates once call has ENDED
  await assertFails(bobDb.collection("call_sessions").doc(callId).collection("candidates").doc("cand_after_end").set({
    candidateId: "cand_after_end",
    senderId: BOB_UID,
    participantUids: [ALICE_UID, BOB_UID],
    sdpMid: "0",
    sdpMLineIndex: 0,
    candidate: "candidate:late",
    createdAt: new Date(),
  }));

  // Cannot reopen an ENDED call session
  await assertFails(bobDb.collection("call_sessions").doc(callId).update({
    status: "ANSWERED",
    answerSdp: "tampered",
    updatedAt: new Date(),
  }));

  // FCM Tokens: owner-only read/write, third parties cannot access or forge tokens
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).collection("fcm_tokens").doc("tok_device_1").set({
    tokenId: "tok_device_1",
    userId: BOB_UID,
    token: "fcm_sample_token_1234567890",
    platform: "ANDROID",
    updatedAt: new Date(),
  }));
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).collection("fcm_tokens").doc("tok_device_1").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("fcm_tokens").doc("tok_device_1").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("fcm_tokens").doc("tok_device_2").set({
    tokenId: "tok_device_2",
    userId: BOB_UID,
    token: "forged_token_1234567890",
    platform: "ANDROID",
    updatedAt: new Date(),
  }));

  // Blocked users cannot ring one another
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const blockId = `block_${BOB_UID}_${ALICE_UID}`;
    await context.firestore().collection("user_blocks").doc(blockId).set({
      blockId,
      blockerId: BOB_UID,
      blockedId: ALICE_UID,
      createdAt: now,
    });
  });

  await assertFails(aliceDb.collection("call_sessions").doc("call_blocked").set({
    callId: "call_blocked",
    callerId: ALICE_UID,
    callerName: "Alice",
    calleeId: BOB_UID,
    calleeName: "Bob",
    participantUids: [ALICE_UID, BOB_UID],
    callType: "VIDEO",
    status: "RINGING",
    offerSdp: "v=0\r\n",
    createdAt: new Date(),
    updatedAt: new Date(),
  }));
});

// 8. Everyday Activities & Emoji Reactions Tests
test("Activity Posts: signed-in users can post and react with emojis; unauth/spoofing/tampering blocked", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const now = new Date();
  const postId = "post_daily_1";

  // Unauthenticated cannot read or post
  await assertFails(unauthDb.collection("activity_posts").get());
  await assertFails(unauthDb.collection("activity_posts").doc(postId).set({
    postId,
    authorId: ALICE_UID,
    authorName: "Alice",
    content: "Unauth post",
    moodEmoji: "☕",
    activityTag: "Coffee Time",
    reactionCounts: {},
    totalReactions: 0,
    createdAt: now,
    updatedAt: now,
  }));

  // Cannot spoof authorId or inflate initial reactions
  await assertFails(bobDb.collection("activity_posts").doc("post_spoof").set({
    postId: "post_spoof",
    authorId: ALICE_UID,
    authorName: "Alice",
    content: "Fake post",
    moodEmoji: "☕",
    activityTag: "Coffee Time",
    reactionCounts: {},
    totalReactions: 0,
    createdAt: now,
    updatedAt: now,
  }));

  await assertFails(aliceDb.collection("activity_posts").doc("post_fake_count").set({
    postId: "post_fake_count",
    authorId: ALICE_UID,
    authorName: "Alice",
    content: "Inflated likes",
    moodEmoji: "🔥",
    activityTag: "Fitness",
    reactionCounts: { "❤️": 999 },
    totalReactions: 999,
    createdAt: now,
    updatedAt: now,
  }));

  // Alice creates a valid everyday activity post
  await assertSucceeds(aliceDb.collection("activity_posts").doc(postId).set({
    postId,
    authorId: ALICE_UID,
    authorName: "Alice Santos",
    authorCity: "Manila",
    content: "Morning coffee by the bay! Sino gising pa?",
    moodEmoji: "☕",
    activityTag: "Morning Vibe",
    reactionCounts: {},
    totalReactions: 0,
    createdAt: now,
    updatedAt: now,
  }));

  // Bob reads feed and reacts with ❤️ in his own activity_reactions subcollection + post counters
  await assertSucceeds(bobDb.collection("activity_posts").orderBy("createdAt", "desc").limit(50).get());
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).collection("activity_reactions").doc(postId).set({
    userId: BOB_UID,
    postId,
    emoji: "❤️",
    updatedAt: new Date(),
  }));
  await assertSucceeds(bobDb.collection("activity_posts").doc(postId).update({
    reactionCounts: { "❤️": 1 },
    totalReactions: 1,
    updatedAt: new Date(),
  }));

  // Bob cannot write into Alice's personal activity_reactions subcollection
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("activity_reactions").doc(postId).set({
    userId: ALICE_UID,
    postId,
    emoji: "👍",
    updatedAt: new Date(),
  }));

  // Bob cannot edit Alice's activity post content or delete Alice's post
  await assertFails(bobDb.collection("activity_posts").doc(postId).update({
    content: "Hacked post text",
    updatedAt: new Date(),
  }));
  await assertFails(bobDb.collection("activity_posts").doc(postId).delete());

  // Alice can delete her own post
  await assertSucceeds(aliceDb.collection("activity_posts").doc(postId).delete());
});

// 9. Chat Message Emoji Reactions Tests
test("Chat Messages: participants can react with emojis without altering other participant's reaction or content", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const charlieDb = googleContext(CHARLIE_UID).firestore();
  const convId = `conv_${ALICE_UID}_${BOB_UID}`;
  const msgId = "msg_emoji_1";
  const now = new Date();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("conversations").doc(convId).set({
      conversationId: convId,
      participantUids: [ALICE_UID, BOB_UID],
      lastMessage: "Kumusta!",
      lastMessageSenderId: ALICE_UID,
      lastMessageTimestamp: now,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("conversations").doc(convId).collection("messages").doc(msgId).set({
      messageId: msgId,
      conversationId: convId,
      senderId: ALICE_UID,
      receiverId: BOB_UID,
      participantUids: [ALICE_UID, BOB_UID],
      content: "Kumusta partner! 😊",
      type: "TEXT",
      isRead: false,
      createdAt: now,
    });
  });

  // Bob reacts with ❤️
  await assertSucceeds(bobDb.collection("conversations").doc(convId).collection("messages").doc(msgId).update({
    reactions: { [BOB_UID]: "❤️" },
  }));

  // Alice adds her own 🔥 reaction while preserving Bob's ❤️
  await assertSucceeds(aliceDb.collection("conversations").doc(convId).collection("messages").doc(msgId).update({
    reactions: { [BOB_UID]: "❤️", [ALICE_UID]: "🔥" },
  }));

  // Alice CANNOT overwrite or remove Bob's reaction
  await assertFails(aliceDb.collection("conversations").doc(convId).collection("messages").doc(msgId).update({
    reactions: { [BOB_UID]: "😢", [ALICE_UID]: "🔥" },
  }));
  await assertFails(aliceDb.collection("conversations").doc(convId).collection("messages").doc(msgId).update({
    reactions: { [ALICE_UID]: "🔥" },
  }));

  // Alice cannot alter message text when adding a reaction
  await assertFails(aliceDb.collection("conversations").doc(convId).collection("messages").doc(msgId).update({
    content: "Edited text",
    reactions: { [BOB_UID]: "❤️", [ALICE_UID]: "👍" },
  }));

  // Non-participant Charlie cannot react
  await assertFails(charlieDb.collection("conversations").doc(convId).collection("messages").doc(msgId).update({
    reactions: { [CHARLIE_UID]: "😂" },
  }));
});

// 10. SOGO PRO Social, Gallery, Account Status, Activities Photo/Comments/Reports & Messaging Tests
test("SOGO PRO: verification fields rejected on client writes, accountStatus owner-only, legacy docs remain updatable", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const ownerDb = googleContext("owner_admin_uid", {
    email: "gptgamestudioph@gmail.com",
    email_verified: true,
    owner: true,
    admin: true,
  }).firestore();
  const past = new Date(Date.now() - 1000);

  // User cannot write legacy isVerifiedMember or verificationStatus fields or set accountStatus=SUSPENDED at create
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    displayName: "Alice",
    age: 25,
    gender: "Female",
    country: "Philippines",
    isVerifiedMember: true,
    createdAt: past,
    updatedAt: past,
  }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    displayName: "Alice",
    age: 25,
    gender: "Female",
    country: "Philippines",
    verificationStatus: "PENDING",
    createdAt: past,
    updatedAt: past,
  }));

  // Valid create without removed verification fields
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    username: "AlicePH25",
    displayName: "Alice",
    age: 25,
    gender: "Female",
    country: "Philippines",
    accountStatus: "ACTIVE",
    createdAt: past,
    updatedAt: past,
  }));

  // Neither user nor owner can write verification fields; user cannot self-suspend
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    verificationStatus: "PENDING",
    updatedAt: new Date(Date.now() - 500),
  }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    accountStatus: "SUSPENDED",
    updatedAt: new Date(Date.now() - 500),
  }));
  await assertFails(ownerDb.collection("users").doc(ALICE_UID).update({
    isVerifiedMember: true,
    verificationStatus: "VERIFIED",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Verified Owner can update accountStatus (e.g., SUSPENDED -> ACTIVE)
  await assertSucceeds(ownerDb.collection("users").doc(ALICE_UID).update({
    accountStatus: "SUSPENDED",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Verified Owner cannot alter member displayName or bio
  await assertFails(ownerDb.collection("users").doc(ALICE_UID).update({
    displayName: "OwnerTampered",
    updatedAt: new Date(Date.now() - 200),
  }));

  // Existing legacy member document already containing verification fields can still update profile/online state
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob Legacy",
      age: 27,
      gender: "Male",
      country: "Philippines",
      isVerifiedMember: true,
      verificationStatus: "VERIFIED",
      accountStatus: "ACTIVE",
      createdAt: past,
      updatedAt: past,
    });
  });
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).update({
    displayName: "Bob Updated",
    isOnline: true,
    updatedAt: new Date(Date.now() - 100),
  }));
});

test("SOGO PRO Gallery & Social Graph: gallery_photos, user_follows, user_favorites, profile_likes, profile_visits", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const charlieDb = googleContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 1000);

  // Gallery photos: owner creates/deletes, signed-in members read, third-party denied
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("gallery_photos").doc("photo_1").set({
      photoId: "photo_1",
      userId: ALICE_UID,
      photoUrl: "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQ==",
      caption: "BGC coffee",
      createdAt: past,
    })
  );
  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).collection("gallery_photos").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("gallery_photos").doc("photo_bob").set({
      photoId: "photo_bob",
      userId: BOB_UID,
      photoUrl: "data:image/jpeg;base64,/9j/4AAQ",
      createdAt: past,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("gallery_photos").doc("photo_1").delete());

  // Follows & Favorites: own-write enforced, anti-self-target enforced
  await assertSucceeds(aliceDb.collection("user_follows").doc(`follow_${ALICE_UID}_${BOB_UID}`).set({
    followId: `follow_${ALICE_UID}_${BOB_UID}`,
    followerId: ALICE_UID,
    followingId: BOB_UID,
    createdAt: past,
  }));
  await assertFails(aliceDb.collection("user_follows").doc(`follow_${ALICE_UID}_${ALICE_UID}`).set({
    followId: `follow_${ALICE_UID}_${ALICE_UID}`,
    followerId: ALICE_UID,
    followingId: ALICE_UID,
    createdAt: past,
  }));

  await assertSucceeds(aliceDb.collection("user_favorites").doc(`fav_${ALICE_UID}_${BOB_UID}`).set({
    favoriteId: `fav_${ALICE_UID}_${BOB_UID}`,
    userId: ALICE_UID,
    targetUserId: BOB_UID,
    createdAt: past,
  }));

  // Profile likes & visits: recipient can read, sender creates, third-party denied
  await assertSucceeds(aliceDb.collection("profile_likes").doc(`like_${ALICE_UID}_${BOB_UID}`).set({
    likeId: `like_${ALICE_UID}_${BOB_UID}`,
    likerId: ALICE_UID,
    likedUserId: BOB_UID,
    likerName: "Alice",
    createdAt: past,
  }));
  await assertSucceeds(bobDb.collection("profile_likes").doc(`like_${ALICE_UID}_${BOB_UID}`).get());
  await assertFails(charlieDb.collection("profile_likes").doc(`like_${ALICE_UID}_${BOB_UID}`).get());

  await assertSucceeds(aliceDb.collection("profile_visits").doc(`visit_${ALICE_UID}_${BOB_UID}`).set({
    visitId: `visit_${ALICE_UID}_${BOB_UID}`,
    visitorId: ALICE_UID,
    visitedUserId: BOB_UID,
    visitorName: "Alice",
    visitedAt: past,
  }));
  await assertSucceeds(bobDb.collection("profile_visits").doc(`visit_${ALICE_UID}_${BOB_UID}`).get());

  // Clean up own records
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("gallery_photos").doc("photo_1").delete());
  await assertSucceeds(aliceDb.collection("user_follows").doc(`follow_${ALICE_UID}_${BOB_UID}`).delete());
  await assertSucceeds(aliceDb.collection("user_favorites").doc(`fav_${ALICE_UID}_${BOB_UID}`).delete());
  await assertSucceeds(aliceDb.collection("profile_likes").doc(`like_${ALICE_UID}_${BOB_UID}`).delete());
});

test("SOGO PRO Activities: photo upload, comments, share counts, and activity_reports moderation", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const ownerDb = googleContext("owner_admin_uid", {
    email: "gptgamestudioph@gmail.com",
    email_verified: true,
    owner: true,
    admin: true,
  }).firestore();
  const past = new Date(Date.now() - 1000);
  const postId = "post_pro_1";

  await assertSucceeds(aliceDb.collection("activity_posts").doc(postId).set({
    postId,
    authorId: ALICE_UID,
    authorName: "Alice",
    authorUsername: "Alice28",
    authorCountry: "Philippines",
    content: "Coffee time! ☕",
    imageUrl: "data:image/jpeg;base64,/9j/4AAQ",
    moodEmoji: "☕",
    activityTag: "Coffee Time",
    reactionCounts: {},
    totalReactions: 0,
    commentCount: 0,
    shareCount: 0,
    createdAt: past,
    updatedAt: past,
  }));

  // Bob adds a comment and increments commentCount without altering content/reactions
  await assertSucceeds(aliceDb.collection("activity_posts").doc(postId).collection("comments").doc("c_1").get());
  await assertSucceeds(bobDb.collection("activity_posts").doc(postId).collection("comments").doc("c_1").set({
    commentId: "c_1",
    postId,
    authorId: BOB_UID,
    authorName: "Bob",
    content: "Sarap ng kape!",
    createdAt: past,
  }));
  await assertSucceeds(bobDb.collection("activity_posts").doc(postId).update({
    commentCount: 1,
    shareCount: 1,
    updatedAt: new Date(Date.now() - 500),
  }));

  // Bob cannot alter post content along with shareCount
  await assertFails(bobDb.collection("activity_posts").doc(postId).update({
    content: "Altered text",
    shareCount: 2,
    updatedAt: new Date(Date.now() - 300),
  }));

  // Bob reports Alice's post; cannot mark REVIEWED himself, verified owner can
  await assertSucceeds(bobDb.collection("activity_reports").doc("arep_1").set({
    reportId: "arep_1",
    reporterId: BOB_UID,
    postId,
    authorId: ALICE_UID,
    postExcerpt: "Coffee time!",
    reason: "Spam",
    status: "PENDING",
    createdAt: past,
  }));
  await assertFails(bobDb.collection("activity_reports").doc("arep_1").update({
    status: "REVIEWED",
  }));
  await assertSucceeds(ownerDb.collection("activity_reports").doc("arep_1").update({
    status: "REVIEWED",
  }));
});

test("SOGO PRO Chat, Notifications & Audit Logs: IMAGE msgs, typing/unread, SAY_HI notifications, audit logs", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const ownerDb = googleContext("owner_admin_uid", {
    email: "gptgamestudioph@gmail.com",
    email_verified: true,
    owner: true,
    admin: true,
  }).firestore();
  const convId = `conv_${ALICE_UID}_${BOB_UID}`;
  const past = new Date(Date.now() - 1000);

  await assertSucceeds(aliceDb.collection("conversations").doc(convId).set({
    conversationId: convId,
    participantUids: [ALICE_UID, BOB_UID],
    lastMessage: "Started a conversation",
    lastMessageSenderId: ALICE_UID,
    unreadCountByUid: { [ALICE_UID]: 0, [BOB_UID]: 0 },
    typingByUid: {},
    lastMessageTimestamp: past,
    createdAt: past,
    updatedAt: past,
  }));

  // Bob updates typingByUid and unreadCountByUid (Action 2) without changing lastMessage
  await assertSucceeds(bobDb.collection("conversations").doc(convId).update({
    typingByUid: { [BOB_UID]: new Date(Date.now() - 500) },
    updatedAt: new Date(Date.now() - 500),
  }));

  // Alice sends an IMAGE message
  await assertSucceeds(aliceDb.collection("conversations").doc(convId).collection("messages").doc("img_1").set({
    messageId: "img_1",
    conversationId: convId,
    senderId: ALICE_UID,
    receiverId: BOB_UID,
    participantUids: [ALICE_UID, BOB_UID],
    content: "Photo",
    type: "IMAGE",
    mediaUrl: "data:image/jpeg;base64,/9j/4AAQ",
    isRead: false,
    createdAt: past,
  }));

  // Cross-user SAY_HI / PROFILE_LIKE notification allowed when senderId == auth.uid; SYSTEM rejected
  await assertSucceeds(aliceDb.collection("notifications").doc("notif_hi_1").set({
    notificationId: "notif_hi_1",
    userId: BOB_UID,
    senderId: ALICE_UID,
    title: "Alice waved at you!",
    body: "Alice said Hi! Tap to chat.",
    type: "SAY_HI",
    isRead: false,
    createdAt: past,
  }));
  await assertFails(aliceDb.collection("notifications").doc("notif_sys_1").set({
    notificationId: "notif_sys_1",
    userId: BOB_UID,
    senderId: ALICE_UID,
    title: "System alert",
    body: "Fake admin alert",
    type: "SYSTEM",
    isRead: false,
    createdAt: past,
  }));

  // Admin audit logs: verified owner creates/reads; regular user fails
  await assertFails(aliceDb.collection("admin_audit_logs").doc("log_fake").set({
    logId: "log_fake",
    adminUid: ALICE_UID,
    action: "VERIFY_MEMBER",
    details: "Escalation",
    createdAt: past,
  }));
  await assertSucceeds(ownerDb.collection("admin_audit_logs").doc("log_real").set({
    logId: "log_real",
    adminUid: "owner_admin_uid",
    action: "VERIFY_MEMBER",
    details: "Verified Alice",
    createdAt: past,
  }));
});

test("SOGO PRO Activities collection (/activities): create, self-only likes toggle, commentIds & comments subcollection", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const charlieDb = googleContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 1000);
  const actId = "act_coffee_1";

  // Impersonating another userId on create fails
  await assertFails(bobDb.collection("activities").doc(actId).set({
    postId: actId,
    userId: ALICE_UID,
    authorId: ALICE_UID,
    username: "AlicePH",
    activityType: "Coffee Time",
    content: "Spoofed post",
    likes: [],
    commentIds: [],
    timestamp: past,
    createdAt: past,
    updatedAt: past,
  }));

  // Valid ActivityPost create in /activities
  await assertSucceeds(aliceDb.collection("activities").doc(actId).set({
    postId: actId,
    userId: ALICE_UID,
    authorId: ALICE_UID,
    username: "AlicePH",
    authorName: "Alice",
    activityType: "Coffee Time",
    activityTag: "Coffee Time",
    moodEmoji: "☕",
    content: "Morning brew in BGC!",
    likes: [],
    commentIds: [],
    reactionCounts: {},
    totalReactions: 0,
    commentCount: 0,
    shareCount: 0,
    timestamp: past,
    createdAt: past,
    updatedAt: past,
  }));

  // Bob toggles his own UID into likes
  await assertSucceeds(bobDb.collection("activities").doc(actId).update({
    likes: [BOB_UID],
    updatedAt: new Date(Date.now() - 800),
  }));

  // Charlie CANNOT inject ALICE_UID or remove BOB_UID from likes
  await assertFails(charlieDb.collection("activities").doc(actId).update({
    likes: [BOB_UID, ALICE_UID],
    updatedAt: new Date(Date.now() - 700),
  }));
  await assertFails(charlieDb.collection("activities").doc(actId).update({
    likes: [CHARLIE_UID],
    updatedAt: new Date(Date.now() - 600),
  }));

  // Bob toggles his own UID out of likes cleanly
  await assertSucceeds(bobDb.collection("activities").doc(actId).update({
    likes: [],
    updatedAt: new Date(Date.now() - 500),
  }));

  // Bob adds a comment and updates commentIds + commentCount
  await assertSucceeds(bobDb.collection("activities").doc(actId).collection("comments").doc("cmt_1").set({
    commentId: "cmt_1",
    postId: actId,
    authorId: BOB_UID,
    authorName: "Bob",
    content: "See you at BGC!",
    createdAt: past,
  }));
  await assertSucceeds(bobDb.collection("activities").doc(actId).update({
    commentIds: ["cmt_1"],
    commentCount: 1,
    updatedAt: new Date(Date.now() - 400),
  }));

  // Bob writes his emoji reaction in /users/{bob}/activity_reactions/{actId} and updates reactionCounts on /activities/{actId}
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).collection("activity_reactions").doc(actId).set({
    userId: BOB_UID,
    postId: actId,
    emoji: "❤️",
    updatedAt: new Date(Date.now() - 450),
  }));
  await assertSucceeds(bobDb.collection("activities").doc(actId).update({
    reactionCounts: { "❤️": 1 },
    totalReactions: 1,
    updatedAt: new Date(Date.now() - 425),
  }));

  // Bob cannot react to a nonexistent activity post or tamper with post text/authorVerified while reacting
  await assertFails(bobDb.collection("users").doc(BOB_UID).collection("activity_reactions").doc("missing_post_999").set({
    userId: BOB_UID,
    postId: "missing_post_999",
    emoji: "👍",
    updatedAt: new Date(Date.now() - 410),
  }));
  await assertFails(bobDb.collection("activities").doc(actId).update({
    content: "Tampered during reaction",
    reactionCounts: { "❤️": 2 },
    totalReactions: 2,
    updatedAt: new Date(Date.now() - 405),
  }));
  await assertFails(bobDb.collection("activities").doc(actId).update({
    authorVerified: true,
    reactionCounts: { "❤️": 2 },
    totalReactions: 2,
    updatedAt: new Date(Date.now() - 404),
  }));

  // When Alice blocks Bob, Bob cannot write activity_reactions or update likes/reactions/comments on Alice's /activities post
  const blockId = `block_${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(aliceDb.collection("user_blocks").doc(blockId).set({
    blockId,
    blockerId: ALICE_UID,
    blockedId: BOB_UID,
    createdAt: past,
  }));
  await assertFails(bobDb.collection("users").doc(BOB_UID).collection("activity_reactions").doc(actId).set({
    userId: BOB_UID,
    postId: actId,
    emoji: "👍",
    updatedAt: new Date(Date.now() - 390),
  }));
  await assertFails(bobDb.collection("activities").doc(actId).update({
    likes: [BOB_UID],
    updatedAt: new Date(Date.now() - 385),
  }));
  await assertFails(bobDb.collection("activities").doc(actId).update({
    reactionCounts: { "👍": 1 },
    totalReactions: 1,
    updatedAt: new Date(Date.now() - 380),
  }));
  await assertFails(bobDb.collection("activities").doc(actId).update({
    commentIds: ["cmt_1", "cmt_blocked"],
    commentCount: 2,
    updatedAt: new Date(Date.now() - 375),
  }));

  // Non-author Bob cannot delete Alice's activity post, Alice can
  await assertFails(bobDb.collection("activities").doc(actId).delete());
  await assertSucceeds(aliceDb.collection("activities").doc(actId).delete());
});

// --- Legacy Profile Identity & Selfie Verification Requests (Frozen pending manual admin cleanup) ---
test("Verification Requests: frozen for all client creates/updates/deletes; owner-only read for cleanup audit", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const ownerDb = googleContext("owner_uid", {
    email: "gptgamestudioph@gmail.com",
    email_verified: true,
    owner: true,
    admin: true,
  }).firestore();

  const past = new Date(Date.now() - 1000);
  const legacyReqId = `ver_selfie_${ALICE_UID}`;

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("verification_requests").doc(legacyReqId).set({
      requestId: legacyReqId,
      userId: ALICE_UID,
      memberDisplayName: "Alice Santos",
      method: "FACE_SELFIE",
      evidencePhotoUrl: "data:image/jpeg;base64,/9j/4AAQ",
      status: "PENDING",
      createdAt: past,
    });
  });

  // Unauthenticated and non-owner reads denied
  await assertFails(unauthDb.collection("verification_requests").doc(legacyReqId).get());
  await assertFails(aliceDb.collection("verification_requests").doc(legacyReqId).get());
  await assertFails(bobDb.collection("verification_requests").get());

  // New submissions, updates, and client deletes are completely blocked (even for owner)
  await assertFails(aliceDb.collection("verification_requests").doc(`ver_new_${ALICE_UID}`).set({
    requestId: `ver_new_${ALICE_UID}`,
    userId: ALICE_UID,
    memberDisplayName: "Alice Santos",
    method: "FACE_SELFIE",
    evidencePhotoUrl: "data:image/jpeg;base64,/9j/4AAQ",
    status: "PENDING",
    createdAt: past,
  }));
  await assertFails(ownerDb.collection("verification_requests").doc(legacyReqId).update({
    status: "APPROVED",
    reviewedAt: new Date(Date.now() - 400),
  }));
  await assertFails(ownerDb.collection("verification_requests").doc(legacyReqId).delete());

  // Verified owner can read legacy records for manual audit/export before Admin SDK purge
  await assertSucceeds(ownerDb.collection("verification_requests").doc(legacyReqId).get());
  await assertSucceeds(ownerDb.collection("verification_requests").get());
});

test("Profile Visits Security: ownership, deterministic visitId, immutable identity fields, and anti-overwrite protection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const charlieDb = googleContext(CHARLIE_UID).firestore();

  const past1 = new Date(Date.now() - 2000);
  const past2 = new Date(Date.now() - 1000);
  const past3 = new Date(Date.now() - 500);
  const visitId = `visit_${ALICE_UID}_${BOB_UID}`;

  // 1. Unauthenticated read and write attempts are denied
  await assertFails(unauthDb.collection("profile_visits").doc(visitId).get());
  await assertFails(unauthDb.collection("profile_visits").where("visitedUserId", "==", BOB_UID).get());
  await assertFails(unauthDb.collection("profile_visits").doc(visitId).set({
    visitId,
    visitorId: ALICE_UID,
    visitedUserId: BOB_UID,
    visitorName: "Unauth",
    visitedAt: past1,
  }));

  // 2. User cannot create a visit using a manipulated/non-deterministic document ID or another visitor's ID prefix
  await assertFails(charlieDb.collection("profile_visits").doc(`visit_${ALICE_UID}_${BOB_UID}`).set({
    visitId: `visit_${ALICE_UID}_${BOB_UID}`,
    visitorId: CHARLIE_UID,
    visitedUserId: BOB_UID,
    visitorName: "Charlie Spoof",
    visitedAt: past1,
  }));
  await assertFails(charlieDb.collection("profile_visits").doc("visit_arbitrary_123").set({
    visitId: "visit_arbitrary_123",
    visitorId: CHARLIE_UID,
    visitedUserId: BOB_UID,
    visitorName: "Charlie Arbitrary",
    visitedAt: past1,
  }));

  // 3. Valid profile visit creation (matches SogoRepository.recordProfileVisit)
  await assertSucceeds(aliceDb.collection("profile_visits").doc(visitId).set({
    visitId,
    visitorId: ALICE_UID,
    visitedUserId: BOB_UID,
    visitorName: "Alice Santos",
    visitorPhotoUrl: "data:image/jpeg;base64,/9j/4AAQ",
    visitedAt: past1,
  }));

  // 4. Existing valid reads preserved (Alice visitor + Bob visitedUser can read & list; Charlie cannot)
  await assertSucceeds(aliceDb.collection("profile_visits").doc(visitId).get());
  await assertSucceeds(bobDb.collection("profile_visits").doc(visitId).get());
  await assertSucceeds(bobDb.collection("profile_visits").where("visitedUserId", "==", BOB_UID).get());
  await assertFails(charlieDb.collection("profile_visits").doc(visitId).get());

  // 5. Valid authorized updates by original visitor succeed (both SogoRepository .set() refresh and .update())
  await assertSucceeds(aliceDb.collection("profile_visits").doc(visitId).set({
    visitId,
    visitorId: ALICE_UID,
    visitedUserId: BOB_UID,
    visitorName: "Alice S.",
    visitedAt: past2,
  }));
  await assertSucceeds(aliceDb.collection("profile_visits").doc(visitId).update({
    visitorName: "Alice Updated",
    visitorPhotoUrl: "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
    visitedAt: past3,
  }));

  // 6. Cross-user overwrite attempts on Alice's existing visit are denied (both Charlie and Bob)
  await assertFails(charlieDb.collection("profile_visits").doc(visitId).set({
    visitId,
    visitorId: CHARLIE_UID,
    visitedUserId: BOB_UID,
    visitorName: "Charlie Hijack",
    visitedAt: new Date(Date.now() - 200),
  }));
  await assertFails(charlieDb.collection("profile_visits").doc(visitId).update({
    visitorId: CHARLIE_UID,
    visitorName: "Charlie Overwrite",
    visitedAt: new Date(Date.now() - 200),
  }));
  await assertFails(bobDb.collection("profile_visits").doc(visitId).update({
    visitorName: "Tampered By Visited",
    visitedAt: new Date(Date.now() - 200),
  }));

  // 7. Visitor cannot mutate immutable identity fields or inject protected/extra fields on update
  await assertFails(aliceDb.collection("profile_visits").doc(visitId).update({
    visitorId: CHARLIE_UID,
    visitedAt: new Date(Date.now() - 200),
  }));
  await assertFails(aliceDb.collection("profile_visits").doc(visitId).update({
    visitedUserId: CHARLIE_UID,
    visitedAt: new Date(Date.now() - 200),
  }));
  await assertFails(aliceDb.collection("profile_visits").doc(visitId).update({
    isVerifiedMember: true,
    visitedAt: new Date(Date.now() - 200),
  }));

  // 8. Unauthenticated and third-party delete denied; visited user and visitor can delete cleanly
  await assertFails(unauthDb.collection("profile_visits").doc(visitId).delete());
  await assertFails(charlieDb.collection("profile_visits").doc(visitId).delete());
  await assertSucceeds(bobDb.collection("profile_visits").doc(visitId).delete());
});

test("Google Provider Enforcement: non-Google and missing provider claims denied across protected collections", async () => {
  const past = new Date(Date.now() - 1000);
  const convId = `conv_${ALICE_UID}_${BOB_UID}`;
  const actId = "act_google_only_1";
  const visitId = `visit_${ALICE_UID}_${BOB_UID}`;

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      age: 25,
      gender: "Female",
      country: "Philippines",
      accountStatus: "ACTIVE",
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("conversations").doc(convId).set({
      conversationId: convId,
      participantUids: [ALICE_UID, BOB_UID],
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("activities").doc(actId).set({
      postId: actId,
      userId: ALICE_UID,
      authorId: ALICE_UID,
      username: "AlicePH",
      activityType: "Coffee",
      content: "Google-only rule check",
      likes: [],
      commentIds: [],
      timestamp: past,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("profile_visits").doc(visitId).set({
      visitId,
      visitorId: ALICE_UID,
      visitedUserId: BOB_UID,
      visitorName: "Alice",
      visitedAt: past,
    });
    await db.collection("admin_dashboard").doc("summary").set({
      totalAuthUsers: 10,
      billingPlan: "SPARK",
    });
    await db.collection("verification_requests").doc("legacy_1").set({
      requestId: "legacy_1",
      userId: ALICE_UID,
      status: "PENDING",
      createdAt: past,
    });
  });

  // Control: Google-authenticated member and Owner succeed
  const googleAlice = googleContext(ALICE_UID).firestore();
  const googleOwner = googleContext("owner_uid", {
    email: "gptgamestudioph@gmail.com",
    email_verified: true,
    owner: true,
    admin: true,
  }).firestore();
  await assertSucceeds(googleAlice.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(googleAlice.collection("conversations").doc(convId).get());
  await assertSucceeds(googleAlice.collection("activities").doc(actId).get());
  await assertSucceeds(googleAlice.collection("profile_visits").doc(visitId).get());
  await assertSucceeds(googleOwner.collection("admin_dashboard").doc("summary").get());
  await assertSucceeds(googleOwner.collection("verification_requests").doc("legacy_1").get());

  // Non-Google and missing/malformed provider claims must be denied everywhere
  const invalidMemberTokens = [
    { label: "password", claims: { firebase: { sign_in_provider: "password" } } },
    { label: "anonymous", claims: { firebase: { sign_in_provider: "anonymous" } } },
    { label: "custom", claims: { firebase: { sign_in_provider: "custom" } } },
    { label: "missing_firebase", claims: {} },
    { label: "empty_firebase_map", claims: { firebase: {} } },
    { label: "malformed_firebase_string", claims: { firebase: "google.com" } },
  ];

  for (const { claims } of invalidMemberTokens) {
    const badAlice = testEnv.authenticatedContext(ALICE_UID, claims).firestore();
    const badCharlie = testEnv.authenticatedContext(CHARLIE_UID, claims).firestore();

    // User profile: read, create, update denied
    await assertFails(badAlice.collection("users").doc(ALICE_UID).get());
    await assertFails(badCharlie.collection("users").doc(CHARLIE_UID).set({
      userId: CHARLIE_UID,
      displayName: "Charlie",
      age: 26,
      gender: "Male",
      country: "Philippines",
      createdAt: past,
      updatedAt: past,
    }));
    await assertFails(badAlice.collection("users").doc(ALICE_UID).update({
      aboutMe: "Non-Google update",
      updatedAt: new Date(Date.now() - 500),
    }));

    // Conversations: read and create denied
    await assertFails(badAlice.collection("conversations").doc(convId).get());
    await assertFails(badAlice.collection("conversations").doc(`conv_${ALICE_UID}_${CHARLIE_UID}`).set({
      conversationId: `conv_${ALICE_UID}_${CHARLIE_UID}`,
      participantUids: [ALICE_UID, CHARLIE_UID],
      createdAt: past,
      updatedAt: past,
    }));

    // Activities: read, create, and likes update denied
    await assertFails(badAlice.collection("activities").doc(actId).get());
    await assertFails(badAlice.collection("activities").doc("act_bad_1").set({
      postId: "act_bad_1",
      userId: ALICE_UID,
      authorId: ALICE_UID,
      username: "AlicePH",
      activityType: "Coffee",
      content: "Should fail",
      likes: [],
      commentIds: [],
      timestamp: past,
      createdAt: past,
      updatedAt: past,
    }));
    await assertFails(badCharlie.collection("activities").doc(actId).update({
      likes: [CHARLIE_UID],
      updatedAt: new Date(Date.now() - 500),
    }));

    // Profile visits: read, create, and update denied
    await assertFails(badAlice.collection("profile_visits").doc(visitId).get());
    await assertFails(badCharlie.collection("profile_visits").doc(`visit_${CHARLIE_UID}_${BOB_UID}`).set({
      visitId: `visit_${CHARLIE_UID}_${BOB_UID}`,
      visitorId: CHARLIE_UID,
      visitedUserId: BOB_UID,
      visitorName: "Charlie",
      visitedAt: past,
    }));
    await assertFails(badAlice.collection("profile_visits").doc(visitId).update({
      visitorName: "Alice Tamper",
      visitedAt: new Date(Date.now() - 500),
    }));

    // Owner token with valid Owner/Admin claims but non-Google / missing provider must also fail
    const badOwner = testEnv.authenticatedContext("owner_bad_provider", {
      email: "gptgamestudioph@gmail.com",
      email_verified: true,
      owner: true,
      admin: true,
      ...claims,
    }).firestore();
    await assertFails(badOwner.collection("admin_dashboard").doc("summary").get());
    await assertFails(badOwner.collection("verification_requests").doc("legacy_1").get());
    await assertFails(badOwner.collection("users").doc(ALICE_UID).update({
      accountStatus: "SUSPENDED",
      updatedAt: new Date(Date.now() - 500),
    }));
  }
});

test("Global Dating Swipes, Passes, Server-Enforced Mutual Matches & Unmatch", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const charlieDb = googleContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 1000);
  const pair = [ALICE_UID, BOB_UID].sort();
  const matchId = `match_${pair[0]}_${pair[1]}`;

  // Cannot forge a match without mutual likes
  await assertFails(aliceDb.collection("dating_matches").doc(matchId).set({
    matchId,
    participantUids: pair,
    status: "MATCHED",
    initiatorId: ALICE_UID,
    isSuperMatch: false,
    createdAt: past,
    updatedAt: past,
  }));

  // Alice likes Bob
  await assertSucceeds(aliceDb.collection("dating_likes").doc(`dlike_${ALICE_UID}_${BOB_UID}`).set({
    likeId: `dlike_${ALICE_UID}_${BOB_UID}`,
    likerId: ALICE_UID,
    likedId: BOB_UID,
    isSuperLike: true,
    likerName: "Alice",
    createdAt: past,
  }));

  // Charlie cannot read Alice -> Bob like or create a like impersonating Alice
  await assertFails(charlieDb.collection("dating_likes").doc(`dlike_${ALICE_UID}_${BOB_UID}`).get());
  await assertFails(charlieDb.collection("dating_likes").doc(`dlike_${ALICE_UID}_${CHARLIE_UID}`).set({
    likeId: `dlike_${ALICE_UID}_${CHARLIE_UID}`,
    likerId: ALICE_UID,
    likedId: CHARLIE_UID,
    isSuperLike: false,
    createdAt: past,
  }));

  // Bob likes Alice back -> Mutual match creation now succeeds
  await assertSucceeds(bobDb.collection("dating_likes").doc(`dlike_${BOB_UID}_${ALICE_UID}`).set({
    likeId: `dlike_${BOB_UID}_${ALICE_UID}`,
    likerId: BOB_UID,
    likedId: ALICE_UID,
    isSuperLike: false,
    likerName: "Bob",
    createdAt: past,
  }));
  await assertSucceeds(bobDb.collection("dating_matches").doc(matchId).set({
    matchId,
    participantUids: pair,
    status: "MATCHED",
    initiatorId: BOB_UID,
    isSuperMatch: true,
    createdAt: past,
    updatedAt: past,
  }));

  // Third party cannot read or unmatch
  await assertFails(charlieDb.collection("dating_matches").doc(matchId).get());
  await assertFails(charlieDb.collection("dating_matches").doc(matchId).update({
    status: "UNMATCHED",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Alice can unmatch cleanly
  await assertSucceeds(aliceDb.collection("dating_matches").doc(matchId).update({
    status: "UNMATCHED",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Alice can record & clear her own dating pass
  const passId = `dpass_${ALICE_UID}_${CHARLIE_UID}`;
  await assertSucceeds(aliceDb.collection("dating_passes").doc(passId).set({
    passId,
    userId: ALICE_UID,
    passedId: CHARLIE_UID,
    createdAt: past,
  }));
  await assertFails(bobDb.collection("dating_passes").doc(passId).get());
  await assertSucceeds(aliceDb.collection("dating_passes").doc(passId).delete());
});

test("Call Permissions (NONE / FRIENDS_AND_MATCHES), Chat Unsend, Archive & Notification Preferences", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const charlieDb = googleContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 1000);

  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).set({
    userId: BOB_UID,
    displayName: "Bob",
    age: 28,
    gender: "Male",
    country: "Philippines",
    callPermission: "FRIENDS_AND_MATCHES",
    directCallsEnabled: true,
    createdAt: past,
    updatedAt: past,
  }));

  // Alice (not friend or matched) cannot initiate a call to Bob when callPermission == FRIENDS_AND_MATCHES
  await assertFails(aliceDb.collection("call_sessions").doc("call_perm_denied").set({
    callId: "call_perm_denied",
    callerId: ALICE_UID,
    callerName: "Alice",
    calleeId: BOB_UID,
    calleeName: "Bob",
    participantUids: [ALICE_UID, BOB_UID].sort(),
    callType: "VIDEO",
    status: "RINGING",
    offerSdp: "v=0",
    durationSeconds: 0,
    createdAt: past,
    updatedAt: past,
  }));

  // Friend accepted allows call, and ends cleanly with durationSeconds + endedReason
  const pair = [ALICE_UID, BOB_UID].sort();
  const frId = `fr_${pair[0]}_${pair[1]}`;
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("friend_requests").doc(frId).set({
      requestId: frId,
      requesterId: ALICE_UID,
      recipientId: BOB_UID,
      participantUids: pair,
      status: "ACCEPTED",
      createdAt: past,
      updatedAt: past,
    });
  });

  await assertSucceeds(aliceDb.collection("call_sessions").doc("call_perm_ok").set({
    callId: "call_perm_ok",
    callerId: ALICE_UID,
    callerName: "Alice",
    calleeId: BOB_UID,
    calleeName: "Bob",
    participantUids: pair,
    callType: "VIDEO",
    status: "RINGING",
    offerSdp: "v=0",
    durationSeconds: 0,
    createdAt: past,
    updatedAt: past,
  }));
  await assertSucceeds(aliceDb.collection("call_sessions").doc("call_perm_ok").update({
    status: "ENDED",
    durationSeconds: 42,
    endedReason: "COMPLETED",
    updatedAt: new Date(Date.now() - 300),
  }));

  // Conversation unsend & self-only hide
  const convId = `conv_${pair[0]}_${pair[1]}`;
  await assertSucceeds(aliceDb.collection("conversations").doc(convId).set({
    conversationId: convId,
    participantUids: pair,
    createdAt: past,
    updatedAt: past,
  }));
  await assertSucceeds(aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_u1").set({
    messageId: "msg_u1",
    conversationId: convId,
    senderId: ALICE_UID,
    receiverId: BOB_UID,
    participantUids: pair,
    content: "Hello!",
    type: "TEXT",
    isRead: false,
    createdAt: past,
  }));

  // Recipient Bob CANNOT unsend Alice's message; sender Alice CAN unsend
  await assertFails(bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_u1").update({
    content: "Message unsent",
    mediaUrl: null,
    isDeleted: true,
    deletedAt: new Date(Date.now() - 250),
  }));
  await assertSucceeds(aliceDb.collection("conversations").doc(convId).collection("messages").doc("msg_u1").update({
    content: "Message unsent",
    mediaUrl: null,
    isDeleted: true,
    deletedAt: new Date(Date.now() - 250),
  }));

  // Participant can hide conversation for self only without overwriting partner entry
  await assertSucceeds(aliceDb.collection("conversations").doc(convId).update({
    [`hiddenByUid.${ALICE_UID}`]: true,
    updatedAt: new Date(Date.now() - 200),
  }));
  await assertFails(charlieDb.collection("conversations").doc(convId).update({
    [`hiddenByUid.${CHARLIE_UID}`]: true,
    updatedAt: new Date(Date.now() - 150),
  }));

  // Notification preferences: owner-only
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("notifications").set({
    prefId: "notifications",
    userId: ALICE_UID,
    chatMessagesEnabled: true,
    likesEnabled: true,
    matchesEnabled: true,
    callsEnabled: true,
    friendRequestsEnabled: true,
    activityAlertsEnabled: false,
    updatedAt: past,
  }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("preferences").doc("notifications").get());
});

// 11. Security Audit Hardening Tests (P1–P3: Privacy, Unread/Typing, Notification Backing, Counter Bounds, Call Delete)
test("Audit T-A: Private birthday isolation, stealth hideOnlineStatus, and blocked profile/gallery/presence denial", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const charlieDb = googleContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 1000);

  // T-A4: Cannot write public birthday on create
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    displayName: "Alice",
    birthday: "2000-05-15",
    age: 26,
    gender: "Female",
    country: "Philippines",
    createdAt: past,
    updatedAt: past,
  }));

  // Valid create without public birthday, and hideOnlineStatus: true cannot coexist with isOnline: true
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    displayName: "Alice",
    age: 26,
    gender: "Female",
    country: "Philippines",
    hideOnlineStatus: true,
    isOnline: true,
    createdAt: past,
    updatedAt: past,
  }));

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    displayName: "Alice",
    age: 26,
    gender: "Female",
    country: "Philippines",
    hideOnlineStatus: true,
    isOnline: false,
    createdAt: past,
    updatedAt: past,
  }));

  // Owner cannot later inject non-null birthday into public doc
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    birthday: "2000-05-15",
    updatedAt: new Date(Date.now() - 500),
  }));

  // Owner writes birthday in private_profile/settings; third-party cannot read or write it
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("private_profile").doc("settings").set({
    userId: ALICE_UID,
    birthday: "2000-05-15",
    updatedAt: past,
  }));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("private_profile").doc("settings").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private_profile").doc("settings").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("private_profile").doc("settings").set({
    userId: ALICE_UID,
    birthday: "1990-01-01",
    updatedAt: past,
  }));

  // hideOnlineStatus: true enforces user_presence isOnline: false and blocks other users' get; list is owner-only
  await assertFails(aliceDb.collection("user_presence").doc(ALICE_UID).set({
    userId: ALICE_UID,
    isOnline: true,
    lastSeen: past,
    updatedAt: past,
  }));
  await assertSucceeds(aliceDb.collection("user_presence").doc(ALICE_UID).set({
    userId: ALICE_UID,
    isOnline: false,
    lastSeen: past,
    updatedAt: past,
  }));
  await assertSucceeds(aliceDb.collection("user_presence").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("user_presence").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("user_presence").get());
  await assertSucceeds(aliceDb.collection("user_presence").where("userId", "==", ALICE_UID).get());

  // Blocked user cannot get blocker's user profile or list/get gallery photos
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("gallery_photos").doc("gp_1").set({
    photoId: "gp_1",
    userId: ALICE_UID,
    photoUrl: "data:image/jpeg;base64,/9j/4AAQ",
    createdAt: past,
  }));
  await assertSucceeds(aliceDb.collection("user_blocks").doc(`block_${ALICE_UID}_${BOB_UID}`).set({
    blockId: `block_${ALICE_UID}_${BOB_UID}`,
    blockerId: ALICE_UID,
    blockedId: BOB_UID,
    createdAt: past,
  }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("gallery_photos").doc("gp_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("gallery_photos").get());
  // Non-blocked Charlie can still read Alice's gallery photos
  await assertSucceeds(charlieDb.collection("users").doc(ALICE_UID).collection("gallery_photos").get());
});

test("Audit T-B: Conversations unread/typing tampering & required isRead on messages denied", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const convId = `conv_${ALICE_UID}_${BOB_UID}`;
  const past = new Date(Date.now() - 1000);

  // Cannot pre-inflate unreadCountByUid on conversation create
  await assertFails(aliceDb.collection("conversations").doc(convId).set({
    conversationId: convId,
    participantUids: [ALICE_UID, BOB_UID],
    unreadCountByUid: { [ALICE_UID]: 0, [BOB_UID]: 999 },
    createdAt: past,
    updatedAt: past,
  }));

  await assertSucceeds(aliceDb.collection("conversations").doc(convId).set({
    conversationId: convId,
    participantUids: [ALICE_UID, BOB_UID],
    lastMessage: "Started",
    lastMessageSenderId: ALICE_UID,
    unreadCountByUid: { [ALICE_UID]: 0, [BOB_UID]: 0 },
    typingByUid: {},
    lastMessageTimestamp: past,
    createdAt: past,
    updatedAt: past,
  }));

  // Action 1: Alice cannot inflate Bob's unreadCount by +999 or forge Bob's typing indicator
  await assertFails(aliceDb.collection("conversations").doc(convId).update({
    lastMessage: "Hi",
    lastMessageSenderId: ALICE_UID,
    lastMessageTimestamp: new Date(Date.now() - 500),
    unreadCountByUid: { [ALICE_UID]: 0, [BOB_UID]: 999 },
    updatedAt: new Date(Date.now() - 500),
  }));
  await assertFails(aliceDb.collection("conversations").doc(convId).update({
    lastMessage: "Hi",
    lastMessageSenderId: ALICE_UID,
    lastMessageTimestamp: new Date(Date.now() - 500),
    unreadCountByUid: { [ALICE_UID]: 0, [BOB_UID]: 1 },
    typingByUid: { [BOB_UID]: new Date(Date.now() - 500) },
    updatedAt: new Date(Date.now() - 500),
  }));

  // Valid +1 unread update succeeds
  await assertSucceeds(aliceDb.collection("conversations").doc(convId).update({
    lastMessage: "Hi",
    lastMessageSenderId: ALICE_UID,
    lastMessageTimestamp: new Date(Date.now() - 400),
    unreadCountByUid: { [ALICE_UID]: 0, [BOB_UID]: 1 },
    updatedAt: new Date(Date.now() - 400),
  }));

  // Action 2: Bob cannot wipe Alice's unread or set own unread to 500, but can reset own unread to 0
  await assertFails(bobDb.collection("conversations").doc(convId).update({
    unreadCountByUid: { [ALICE_UID]: 0, [BOB_UID]: 500 },
    updatedAt: new Date(Date.now() - 300),
  }));
  await assertFails(bobDb.collection("conversations").doc(convId).update({
    typingByUid: { [ALICE_UID]: new Date(Date.now() - 300) },
    updatedAt: new Date(Date.now() - 300),
  }));
  await assertSucceeds(bobDb.collection("conversations").doc(convId).update({
    unreadCountByUid: { [ALICE_UID]: 0, [BOB_UID]: 0 },
    updatedAt: new Date(Date.now() - 250),
  }));

  // Messages: omitting isRead on create fails
  await assertFails(aliceDb.collection("conversations").doc(convId).collection("messages").doc("m_no_read").set({
    messageId: "m_no_read",
    conversationId: convId,
    senderId: ALICE_UID,
    receiverId: BOB_UID,
    participantUids: [ALICE_UID, BOB_UID],
    content: "Missing isRead",
    type: "TEXT",
    createdAt: past,
  }));
});

test("Audit T-C & T-E & T-F: Activity counter inflation, unbacked notifications, nonexistent/suspended calls, and ICE candidate delete", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 1000);
  // Create clean /activities post with empty commentIds
  const actId2 = "act_bounds_2";
  await assertSucceeds(aliceDb.collection("activities").doc(actId2).set({
    postId: actId2,
    userId: ALICE_UID,
    authorId: ALICE_UID,
    username: "AlicePH",
    activityType: "Travel",
    content: "Bounds check",
    likes: [],
    commentIds: [],
    reactionCounts: {},
    totalReactions: 0,
    commentCount: 0,
    shareCount: 0,
    timestamp: past,
    createdAt: past,
    updatedAt: past,
  }));

  // Bob cannot react without creating users/bob/activity_reactions/act_bounds_2, nor jump totalReactions to 999
  await assertFails(bobDb.collection("activities").doc(actId2).update({
    reactionCounts: { "❤️": 1 },
    totalReactions: 1,
    updatedAt: new Date(Date.now() - 500),
  }));
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).collection("activity_reactions").doc(actId2).set({
    userId: BOB_UID,
    postId: actId2,
    emoji: "❤️",
    updatedAt: past,
  }));
  await assertFails(bobDb.collection("activities").doc(actId2).update({
    reactionCounts: { "❤️": 999 },
    totalReactions: 999,
    updatedAt: new Date(Date.now() - 400),
  }));
  await assertSucceeds(bobDb.collection("activities").doc(actId2).update({
    reactionCounts: { "❤️": 1 },
    totalReactions: 1,
    updatedAt: new Date(Date.now() - 390),
  }));

  // Bob cannot inflate commentCount or shareCount by +50, but valid +1 comment/share succeeds
  await assertFails(bobDb.collection("activities").doc(actId2).update({
    commentIds: ["c1"],
    commentCount: 50,
    updatedAt: new Date(Date.now() - 380),
  }));
  await assertFails(bobDb.collection("activities").doc(actId2).update({
    shareCount: 50,
    updatedAt: new Date(Date.now() - 370),
  }));
  await assertSucceeds(bobDb.collection("activities").doc(actId2).update({
    commentIds: ["c1"],
    commentCount: 1,
    shareCount: 1,
    updatedAt: new Date(Date.now() - 360),
  }));

  // Notifications: forged MUTUAL_MATCH / INCOMING_CALL without backing doc must fail
  await assertFails(aliceDb.collection("notifications").doc("n_fake_match").set({
    notificationId: "n_fake_match",
    userId: BOB_UID,
    senderId: ALICE_UID,
    title: "Mutual Match",
    body: "Fake",
    type: "MUTUAL_MATCH",
    data: ALICE_UID,
    isRead: false,
    createdAt: past,
  }));
  await assertFails(aliceDb.collection("notifications").doc("n_fake_call").set({
    notificationId: "n_fake_call",
    userId: BOB_UID,
    senderId: ALICE_UID,
    title: "Incoming Call",
    body: "Fake call",
    type: "INCOMING_CALL",
    data: "nonexistent_call",
    isRead: false,
    createdAt: past,
  }));

  // Call sessions: calling nonexistent user or suspended user denied
  await assertFails(aliceDb.collection("call_sessions").doc("call_no_callee").set({
    callId: "call_no_callee",
    callerId: ALICE_UID,
    callerName: "Alice",
    calleeId: "missing_user_999",
    calleeName: "Ghost",
    participantUids: [ALICE_UID, "missing_user_999"].sort(),
    callType: "AUDIO",
    status: "RINGING",
    offerSdp: "v=0",
    createdAt: past,
    updatedAt: past,
  }));

  // Seed Bob active, Alice calls Bob -> Bob cannot delete caller's ICE candidate or active ANSWERED session
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      age: 27,
      gender: "Male",
      country: "Philippines",
      accountStatus: "ACTIVE",
      directCallsEnabled: true,
      callPermission: "EVERYONE",
      createdAt: past,
      updatedAt: past,
    });
  });

  const callId = "call_cand_owner";
  const pair = [ALICE_UID, BOB_UID].sort();
  await assertSucceeds(aliceDb.collection("call_sessions").doc(callId).set({
    callId,
    callerId: ALICE_UID,
    callerName: "Alice",
    calleeId: BOB_UID,
    calleeName: "Bob",
    participantUids: pair,
    callType: "VIDEO",
    status: "RINGING",
    offerSdp: "v=0",
    createdAt: past,
    updatedAt: past,
  }));
  await assertSucceeds(aliceDb.collection("call_sessions").doc(callId).collection("candidates").doc("c_a1").set({
    candidateId: "c_a1",
    senderId: ALICE_UID,
    participantUids: pair,
    sdpMid: "0",
    sdpMLineIndex: 0,
    candidate: "candidate:1",
    createdAt: past,
  }));
  // Bob cannot delete Alice's ICE candidate
  await assertFails(bobDb.collection("call_sessions").doc(callId).collection("candidates").doc("c_a1").delete());
  // Bob answers call; Bob cannot delete an active ANSWERED call session directly
  await assertSucceeds(bobDb.collection("call_sessions").doc(callId).update({
    status: "ANSWERED",
    answerSdp: "v=0",
    updatedAt: new Date(Date.now() - 300),
  }));
  await assertFails(bobDb.collection("call_sessions").doc(callId).delete());
  // Alice ends call & deletes own candidate + ended session
  await assertSucceeds(aliceDb.collection("call_sessions").doc(callId).update({
    status: "ENDED",
    updatedAt: new Date(Date.now() - 200),
  }));
  await assertSucceeds(aliceDb.collection("call_sessions").doc(callId).collection("candidates").doc("c_a1").delete());
  await assertSucceeds(bobDb.collection("call_sessions").doc(callId).delete());
});

test("Global Social Platform: Extended profile fields, message requests, quoted replies, stories, community groups, comment replies, and NEW_FOLLOWER notifications", async () => {
  const aliceDb = googleContext(ALICE_UID).firestore();
  const bobDb = googleContext(BOB_UID).firestore();
  const charlieDb = googleContext(CHARLIE_UID).firestore();
  const past = new Date(Date.now() - 1000);
  const future24h = new Date(Date.now() + 24 * 60 * 60 * 1000);

  // 1. Extended UserProfile fields (languages, preferredLanguage, activityStatus, privacy controls)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set({
    userId: ALICE_UID,
    displayName: "Alice Global",
    age: 26,
    gender: "Female",
    country: "Philippines",
    languages: ["English", "Filipino"],
    preferredLanguage: "fil",
    activityStatus: "Coffee & language exchange",
    profilePrivacy: "PUBLIC",
    storyPrivacy: "FRIENDS",
    messageRequestMode: "FRIENDS_AND_MATCHES_DIRECT",
    createdAt: past,
    updatedAt: past,
  }));
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).set({
    userId: BOB_UID,
    displayName: "Bob",
    age: 28,
    gender: "Male",
    country: "Japan",
    languages: ["Japanese", "English"],
    preferredLanguage: "ja",
    profilePrivacy: "PUBLIC",
    storyPrivacy: "PUBLIC",
    messageRequestMode: "FRIENDS_AND_MATCHES_DIRECT",
    createdAt: past,
    updatedAt: past,
  }));
  // Client still cannot write legacy verification field
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({
    isVerifiedMember: true,
    updatedAt: new Date(Date.now() - 500),
  }));

  // 2. Follow & NEW_FOLLOWER notification (forged without follow doc fails; backed succeeds)
  await assertFails(bobDb.collection("notifications").doc("n_follow_forged").set({
    notificationId: "n_follow_forged",
    userId: ALICE_UID,
    senderId: BOB_UID,
    title: "New Follower",
    body: "Bob followed you",
    type: "NEW_FOLLOWER",
    data: BOB_UID,
    isRead: false,
    createdAt: past,
  }));
  await assertSucceeds(bobDb.collection("user_follows").doc(`follow_${BOB_UID}_${ALICE_UID}`).set({
    followId: `follow_${BOB_UID}_${ALICE_UID}`,
    followerId: BOB_UID,
    followingId: ALICE_UID,
    createdAt: past,
  }));
  await assertSucceeds(bobDb.collection("notifications").doc("n_follow_ok").set({
    notificationId: "n_follow_ok",
    userId: ALICE_UID,
    senderId: BOB_UID,
    title: "New Follower",
    body: "Bob started following you",
    type: "NEW_FOLLOWER",
    data: BOB_UID,
    isRead: false,
    createdAt: past,
  }));

  // 3. Conversation Message Requests + Quoted Replies
  const convId = `conv_${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(aliceDb.collection("conversations").doc(convId).set({
    conversationId: convId,
    participantUids: [ALICE_UID, BOB_UID],
    requestStatus: "PENDING",
    requestedByUid: ALICE_UID,
    unreadCountByUid: { [ALICE_UID]: 0, [BOB_UID]: 0 },
    typingByUid: {},
    createdAt: past,
    updatedAt: past,
  }));
  // Sender cannot self-accept their own message request
  await assertFails(aliceDb.collection("conversations").doc(convId).update({
    requestStatus: "ACCEPTED",
    requestAcceptedByUid: ALICE_UID,
    updatedAt: new Date(Date.now() - 400),
  }));
  // Recipient Bob accepts the message request
  await assertSucceeds(bobDb.collection("conversations").doc(convId).update({
    requestStatus: "ACCEPTED",
    requestAcceptedByUid: BOB_UID,
    updatedAt: new Date(Date.now() - 300),
  }));
  // Quoted reply message
  await assertSucceeds(bobDb.collection("conversations").doc(convId).collection("messages").doc("msg_q1").set({
    messageId: "msg_q1",
    conversationId: convId,
    senderId: BOB_UID,
    receiverId: ALICE_UID,
    participantUids: [ALICE_UID, BOB_UID],
    content: "Welcome to Tokyo!",
    type: "TEXT",
    replyToMessageId: "msg_0",
    replyToSenderName: "Alice Global",
    replyToContent: "Konnichiwa!",
    isRead: false,
    reactions: {},
    isDeleted: false,
    createdAt: past,
  }));

  // 4. 24h Stories (PUBLIC / FRIENDS / ONLY_ME)
  await assertSucceeds(aliceDb.collection("stories").doc("st_pub_1").set({
    storyId: "st_pub_1",
    authorId: ALICE_UID,
    authorName: "Alice Global",
    text: "Sunset in Manila Bay!",
    backgroundHex: "#9E1B32",
    privacy: "PUBLIC",
    viewerIds: [],
    reactions: {},
    createdAt: past,
    expiresAt: future24h,
  }));
  await assertSucceeds(aliceDb.collection("stories").doc("st_priv_1").set({
    storyId: "st_priv_1",
    authorId: ALICE_UID,
    authorName: "Alice Global",
    text: "Private draft",
    backgroundHex: "#1D1B22",
    privacy: "ONLY_ME",
    viewerIds: [],
    reactions: {},
    createdAt: past,
    expiresAt: future24h,
  }));
  // Bob cannot get or update Alice's ONLY_ME story
  await assertFails(bobDb.collection("stories").doc("st_priv_1").get());
  await assertFails(bobDb.collection("stories").doc("st_priv_1").update({
    viewerIds: [BOB_UID],
  }));
  // Bob can view + react to Alice's PUBLIC story
  await assertSucceeds(bobDb.collection("stories").doc("st_pub_1").update({
    viewerIds: [BOB_UID],
    reactions: { [BOB_UID]: "🔥" },
  }));
  // Charlie cannot query ONLY_ME stories
  await assertFails(charlieDb.collection("stories").where("privacy", "==", "ONLY_ME").get());
  await assertSucceeds(bobDb.collection("stories").where("privacy", "in", ["PUBLIC", "FRIENDS"]).get());

  // 5. Community Groups, Memberships, Group Posts & Nested Comment Replies
  const groupId = "grp_lang_1";
  const cgmBatch = aliceDb.batch();
  cgmBatch.set(aliceDb.collection("community_groups").doc(groupId), {
    groupId,
    name: "Manila to Tokyo Friends",
    description: "Cultural exchange, food spots, and language practice.",
    category: "Language Exchange",
    language: "English & Japanese",
    countryScope: "Global",
    coverEmoji: "🌏",
    creatorId: ALICE_UID,
    creatorName: "Alice Global",
    memberCount: 1,
    createdAt: past,
    updatedAt: past,
  });
  cgmBatch.set(aliceDb.collection("community_group_members").doc(`cgm_${groupId}_${ALICE_UID}`), {
    membershipId: `cgm_${groupId}_${ALICE_UID}`,
    groupId,
    userId: ALICE_UID,
    role: "CREATOR",
    joinedAt: past,
  });
  await assertSucceeds(cgmBatch.commit());

  // Bob joins group atomically (+1 memberCount)
  const joinBatch = bobDb.batch();
  joinBatch.set(bobDb.collection("community_group_members").doc(`cgm_${groupId}_${BOB_UID}`), {
    membershipId: `cgm_${groupId}_${BOB_UID}`,
    groupId,
    userId: BOB_UID,
    role: "MEMBER",
    joinedAt: past,
  });
  joinBatch.update(bobDb.collection("community_groups").doc(groupId), {
    memberCount: 2,
    updatedAt: new Date(Date.now() - 200),
  });
  await assertSucceeds(joinBatch.commit());

  // Post linked to existing group + nested comment reply
  await assertSucceeds(aliceDb.collection("activities").doc("act_grp_1").set({
    postId: "act_grp_1",
    userId: ALICE_UID,
    authorId: ALICE_UID,
    username: "Alice Global",
    authorName: "Alice Global",
    activityType: "Language Exchange",
    content: "Anyone practicing Tagalog today?",
    likes: [],
    commentIds: [],
    reactionCounts: {},
    totalReactions: 0,
    commentCount: 0,
    shareCount: 0,
    groupId,
    groupName: "Manila to Tokyo Friends",
    timestamp: past,
    createdAt: past,
    updatedAt: past,
  }));
  await assertSucceeds(bobDb.collection("activities").doc("act_grp_1").collection("comments").doc("c_reply_1").set({
    commentId: "c_reply_1",
    postId: "act_grp_1",
    authorId: BOB_UID,
    authorName: "Bob",
    content: "Yes! Kumusta!",
    parentCommentId: "c_root_1",
    replyToAuthorName: "Alice Global",
    createdAt: past,
  }));
});



