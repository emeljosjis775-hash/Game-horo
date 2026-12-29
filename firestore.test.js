const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_host_1";
const BOB_UID = "bob_member_2";
const EVE_UID = "eve_outsider_3";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowPast(offsetMs = 1000) {
  return new Date(Date.now() - offsetMs);
}

function makeRoomPayload(overrides = {}) {
  const ts = nowPast(5000);
  return {
    code: "DK74X2",
    name: "Malam Desa Kelam",
    hostId: ALICE_UID,
    hostName: "Alice",
    privateRoom: false,
    status: "WAITING",
    maxPlayers: 4,
    memberUids: [ALICE_UID],
    playerCount: 1,
    difficulty: "NORMAL",
    monsterX: 0.0,
    monsterZ: -45.0,
    monsterState: "PATROL",
    ritualProgress: 0,
    generatorOn: false,
    collectedItemIds: [],
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
}

function makePlayerPayload(uid, roomId, overrides = {}) {
  const ts = nowPast(5000);
  return {
    userId: uid,
    roomId,
    displayName: uid === ALICE_UID ? "Alice" : "Bob",
    ready: false,
    x: 0.0,
    y: 0.0,
    z: 28.0,
    yaw: 0.0,
    hp: 100,
    stamina: 100,
    crouching: false,
    sprinting: false,
    flashlightOn: true,
    hidden: false,
    downed: false,
    alive: true,
    bleedOutSec: 60,
    reviveProgress: 0,
    voiceActive: false,
    createdAt: ts,
    updatedAt: ts,
    ...overrides,
  };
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("rooms").where("privateRoom", "==", false).where("status", "==", "WAITING").get());
  await assertFails(unauth.collection("rooms").doc("room_DK74X2").set(makeRoomPayload()));
  await assertFails(unauth.collection("player_profiles").doc(ALICE_UID).get());
});

test("Host creates public room, Bob joins, host starts, cooperative progress & revive succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();
  const roomRef = "room_DK74X2";

  // Host creates room (no @DocumentId `id` key)
  await assertSucceeds(aliceDb.collection("rooms").doc(roomRef).set(makeRoomPayload()));

  // Public waiting query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("rooms").where("privateRoom", "==", false).where("status", "==", "WAITING").get()
  );
  await assertFails(bobDb.collection("rooms").get());

  // Host creates player doc
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomRef).collection("players").doc(ALICE_UID).set(makePlayerPayload(ALICE_UID, roomRef))
  );

  // Bob joins waiting room
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomRef).update({
      memberUids: [ALICE_UID, BOB_UID],
      playerCount: 2,
      updatedAt: nowPast(1000),
    })
  );

  // Bob creates his player doc
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomRef).collection("players").doc(BOB_UID).set(makePlayerPayload(BOB_UID, roomRef))
  );

  // Eve (outsider) cannot read player docs or spoof Bob's doc
  await assertFails(eveDb.collection("rooms").doc(roomRef).collection("players").doc(BOB_UID).get());
  await assertFails(bobDb.collection("rooms").doc(roomRef).collection("players").get());

  // Bob cannot start game (host only)
  await assertFails(
    bobDb.collection("rooms").doc(roomRef).update({
      status: "PLAYING",
      updatedAt: nowPast(500),
    })
  );

  // Host starts game and syncs monster
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomRef).update({
      status: "PLAYING",
      monsterX: 12.5,
      monsterZ: -10.0,
      monsterState: "CHASE",
      updatedAt: nowPast(500),
    })
  );

  // Bob updates cooperative world progress (collects item & turns generator on)
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomRef).update({
      generatorOn: true,
      collectedItemIds: ["key_house", "fuse_hospital"],
      updatedAt: nowPast(400),
    })
  );

  // Bob gets downed and Alice revives him
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomRef).collection("players").doc(BOB_UID).update({
      downed: true,
      hp: 0,
      bleedOutSec: 55,
      reviveProgress: 0,
      updatedAt: nowPast(300),
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomRef).collection("players").doc(BOB_UID).update({
      downed: false,
      hp: 50,
      bleedOutSec: 60,
      reviveProgress: 100,
      updatedAt: nowPast(200),
    })
  );

  // Quick chat message works with aligned array-contains query
  await assertSucceeds(
    bobDb.collection("rooms").doc(roomRef).collection("messages").doc("msg_1").set({
      senderId: BOB_UID,
      senderName: "Bob",
      text: "Monster di rumah sakit!",
      quickType: "MONSTER",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: nowPast(100),
    })
  );
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomRef).collection("messages").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    eveDb.collection("rooms").doc(roomRef).collection("messages").where("memberUids", "array-contains", EVE_UID).get()
  );

  // Terminal state lock: once VICTORY, no further updates allowed
  await assertSucceeds(
    aliceDb.collection("rooms").doc(roomRef).update({
      status: "VICTORY",
      ritualProgress: 3,
      updatedAt: nowPast(50),
    })
  );
  await assertFails(
    aliceDb.collection("rooms").doc(roomRef).update({
      status: "PLAYING",
      updatedAt: nowPast(10),
    })
  );
});

test("Private rooms are hidden from list queries and reject poisoned future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const eveDb = testEnv.authenticatedContext(EVE_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("rooms").doc("room_PRIV99").set(makeRoomPayload({ code: "PRIV99", privateRoom: true }))
  );

  // Public query must not expose private room, direct query for private rooms must fail
  await assertFails(eveDb.collection("rooms").where("privateRoom", "==", true).get());

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("rooms").doc("room_BADTS1").set(
      makeRoomPayload({
        code: "BADTS1",
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );
});

test("Player profile is strictly owner-only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast(3000);

  await assertSucceeds(
    aliceDb.collection("player_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      matchesPlayed: 1,
      wins: 1,
      revives: 0,
      bestTimeSec: 320,
      graphicsQuality: "HIGH",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("player_profiles").doc(ALICE_UID).get());
  await assertFails(
    aliceDb.collection("player_profiles").doc(ALICE_UID).update({
      graphicsQuality: "INVALID",
      updatedAt: nowPast(100),
    })
  );
});
