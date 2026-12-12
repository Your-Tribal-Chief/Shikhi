# Firebase সেটআপ গাইড (Shikhi)

> এই গাইড **নতুন, আলাদা** Firebase প্রজেক্টের জন্য। আগের কোনো Firebase প্রজেক্টে কিছু বদলাবেন না।
> প্রজেক্ট সবসময় **Spark (free)** plan-এ থাকবে। "Upgrade" / "Blaze" / billing-এর কোনো বাটনে চাপবেন না।
> কোনো key, password বা service-account JSON চ্যাটে বা repo-তে দেবেন না।

## স্থির মানগুলো

| বিষয় | মান |
|---|---|
| Project name | `Shikhi Education` |
| Project ID | `shikhi-education` (না পেলে `shikhi-education-bd`, তারপর `shikhi-edu-app`) |
| Android package name | `com.shikhi.education` |
| Firestore location | `asia-southeast1` (Singapore) — **পরে বদলানো যায় না** |
| Firestore mode | Native, Standard edition, `(default)` database, production mode |

## ধাপ ১ — প্রজেক্ট তৈরি
1. https://console.firebase.google.com → **Create a project**।
2. নাম `Shikhi Education`; project ID `shikhi-education` (pencil আইকনে চাপ দিয়ে দেখুন)।
3. Gemini/AI assistance আর **Google Analytics বন্ধ** রাখুন (ছোট শিক্ষার্থীদের ডেটা কম সংগ্রহের জন্য)।
4. তৈরি হলে Project settings → **Usage and billing**-এ plan **Spark** দেখাচ্ছে কিনা নিশ্চিত করুন।

## ধাপ ২ — Authentication
1. Build → Authentication → **Get started**।
2. Sign-in method → **Email/Password** → Enable (Email link বন্ধ) → Save।
3. **Google** → Enable → support email বেছে নিন → Save।
   (Google login কাজ করতে Android app-এর SHA-1 লাগবে — CI-এর debug keystore তৈরি হলে আমরা পরে যোগ করব।)
4. Settings → **User actions** → "Enable create (sign-up)" চালু থাকবে; "Email enumeration protection" চালু রাখুন।

## ধাপ ৩ — Cloud Firestore
1. Build → Firestore Database → **Create database**।
2. Edition: Standard · Database ID: `(default)` · Location: **asia-southeast1 (Singapore)**।
3. **Start in production mode** → Create।
4. **Rules** ট্যাবে repo-র `firebase/firestore.rules` ফাইলের পুরো লেখা বসিয়ে **Publish**।
   ফাইল: https://github.com/Your-Tribal-Chief/Shikhi/blob/main/firebase/firestore.rules (Raw বাটন)

## ধাপ ৪ — Android app রেজিস্টার
1. Project Overview → **Add app** → Android।
2. Package name: `com.shikhi.education` · nickname: `Shikhi Android` · SHA-1 আপাতত ফাঁকা।
3. **google-services.json** ডাউনলোড করুন।
4. GitHub → Shikhi repo → Settings → Secrets and variables → Actions → **New repository secret**:
   - Name: `GOOGLE_SERVICES_JSON`
   - Value: ফাইলের পুরো লেখা (খুলে copy-paste)।
   (এটা গোপন নয়, তবে repo public হওয়ায় secret হিসেবে রাখছি; CI build-এর সময় ফাইলটা তৈরি করবে।)

## ধাপ ৫ — Cloud Messaging
Project settings → **Cloud Messaging** → "Firebase Cloud Messaging API (V1)" **Enabled** আছে কিনা দেখুন। Legacy API চালু করার দরকার নেই।

## ধাপ ৬ — Service account key (Worker-এর জন্য)
1. Project settings → **Service accounts** → Firebase Admin SDK → **Generate new private key**।
2. ডাউনলোড হওয়া JSON-এর পুরো লেখা GitHub secret হিসেবে বসান:
   - Name: `FIREBASE_SERVICE_ACCOUNT`
3. বসানোর পর কম্পিউটার থেকে ফাইলটা **মুছে ফেলুন**। এটা কখনো চ্যাটে বা repo-তে দেবেন না।

## ধাপ ৭ — App Check (এখন শুধু রেজিস্টার, enforce নয়)
Build → App Check → Apps → Android app → **Play Integrity** provider রেজিস্টার করা যাবে পরে (SHA-256 লাগবে)।
এখন **কোনো সার্ভিসে Enforce চালু করবেন না** — না হলে app কাজ করবে না।

## ধাপ ৮ — যাচাই
- Authentication → Users ট্যাব খোলে (খালি) ✔
- Firestore → Rules-এ প্রকাশিত rules দেখা যায় ✔ · Location `asia-southeast1` ✔
- GitHub secrets: `GROQ_API_KEY`, `GOOGLE_SERVICES_JSON`, `FIREBASE_SERVICE_ACCOUNT` ✔
- Plan: Spark ✔
