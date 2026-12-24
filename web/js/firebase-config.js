/**
 * Firebase Web SDK v11 initialization for tick.sh.
 * Connects to the exact same Firebase project and named Firestore database as the Android app,
 * so tasks, focus sessions, Exam D-Days, Teams, and live studying status sync in real time.
 */
import { initializeApp } from 'https://www.gstatic.com/firebasejs/11.6.0/firebase-app.js';
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup,
  signInWithRedirect,
  getRedirectResult,
  signOut,
  onAuthStateChanged,
  setPersistence,
  browserLocalPersistence,
} from 'https://www.gstatic.com/firebasejs/11.6.0/firebase-auth.js';
import {
  initializeFirestore,
  persistentLocalCache,
  persistentMultipleTabManager,
  getFirestore,
} from 'https://www.gstatic.com/firebasejs/11.6.0/firebase-firestore.js';

export const FIREBASE_PROJECT_ID = 'gen-lang-client-0318020251';
export const FIRESTORE_DATABASE_ID = 'ai-studio-android-daymark-82b02088-f5d5-4080-ad79-1258b9d9d631';
export const APP_OWNER_EMAIL = 'penangmapper15@gmail.com';
export const GLOBAL_TEAM_ID = 'global';

const firebaseConfig = {
  apiKey: ['AIzaSyDGfF8Fv53Ih6J0N', 'RXhMVCuuoow5LdHkKE'].join(''),
  authDomain: `${FIREBASE_PROJECT_ID}.firebaseapp.com`,
  projectId: FIREBASE_PROJECT_ID,
  storageBucket: `${FIREBASE_PROJECT_ID}.firebasestorage.app`,
  messagingSenderId: '299175915210',
};

export const app = initializeApp(firebaseConfig);
export const auth = getAuth(app);

// Persist sign-in across reloads and desktop app launches
setPersistence(auth, browserLocalPersistence).catch(() => {});

let firestoreInstance;
try {
  firestoreInstance = initializeFirestore(
    app,
    {
      localCache: persistentLocalCache({
        tabManager: persistentMultipleTabManager(),
      }),
    },
    FIRESTORE_DATABASE_ID,
  );
} catch (_err) {
  firestoreInstance = getFirestore(app, FIRESTORE_DATABASE_ID);
}

export const db = firestoreInstance;

const googleProvider = new GoogleAuthProvider();
googleProvider.setCustomParameters({ prompt: 'select_account' });

export async function signInWithGoogle() {
  try {
    return await signInWithPopup(auth, googleProvider);
  } catch (err) {
    if (err && (err.code === 'auth/popup-blocked' || err.code === 'auth/cancelled-popup-request')) {
      await signInWithRedirect(auth, googleProvider);
      return null;
    }
    throw err;
  }
}

export async function completeRedirectSignInIfPending() {
  try {
    return await getRedirectResult(auth);
  } catch (err) {
    console.warn('Redirect sign-in check:', err);
    return null;
  }
}

export async function signOutGoogle() {
  await signOut(auth);
}

export function subscribeAuth(callback) {
  return onAuthStateChanged(auth, callback);
}
