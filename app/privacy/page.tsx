import { CONTACT_EMAIL, LegalPage } from '../legal'

export const metadata = { title: 'Privacy policy · tea4tea' }

export default function Privacy() {
  return (
    <LegalPage title="Privacy policy">
      <p className="lede">tea4tea is a tester exchange: you test other people’s Android apps to earn credits, and spend credits on testers for your own. This page explains what we collect to make that work, and nothing more.</p>

      <h2>What we collect</h2>
      <ul>
        <li><b>Your account.</b> Name, email address and profile picture (from Google if you sign in with Google). Passwords are handled by our authentication provider and never stored in plain text.</li>
        <li><b>Your Google Play email</b>, if you set one, so hosts can add you to their closed-test tester list.</li>
        <li><b>Google Play Console access</b>, only if you grant it at sign-in or in Settings. We store an encrypted access token and the Google account’s email, and use them to list the apps you publish and read their store listing (title, description, icon, category). We never change anything in your Play Console.</li>
        <li><b>Tables and tests.</b> The apps you add, the tables you host or join, your test progress and your credit history.</li>
        <li><b>Your phone, if you turn on verification in the Android app.</b> The app checks only whether the apps from your tables are installed from Google Play, about twice a day, and sends us that result. It does not read your other apps, files, messages, location or contacts. We store the phone’s name and a device token.</li>
      </ul>

      <h2>How we use it</h2>
      <ul>
        <li>To run your account, tables and credits, and to verify tests.</li>
        <li>Hosts see each tester’s name, picture, Google Play email and test progress, so they can add testers in Play Console.</li>
        <li>We don’t sell your data, show ads, or use third-party trackers.</li>
      </ul>

      <h2>Google user data</h2>
      <p>tea4tea’s use and transfer of information received from Google APIs adheres to the <a href="https://developers.google.com/terms/api-services-user-data-policy" target="_blank" rel="noreferrer">Google API Services User Data Policy</a>, including the Limited Use requirements. Google data is used only to provide the features described above, is never used for advertising, and is never transferred to others except as needed to run the service or required by law.</p>

      <h2>Who processes it</h2>
      <p>Our database and sign-in run on Supabase; Google provides sign-in and the Play APIs; our website is served by our hosting provider. They process data only to provide those services. If you buy credits, the payment provider handles your payment details; we never see your card.</p>

      <h2>Cookies</h2>
      <p>We use a sign-in session cookie and a cookie for your theme. No advertising or analytics cookies.</p>

      <h2>Keeping and deleting your data</h2>
      <p>We keep your data while you have an account. Delete it anytime in <b>Settings → Account → Delete account</b> (on the web or in the app): your profile, apps, tables, tests, credits and devices are erased and Google access is revoked. Disconnecting Google Play in Settings removes only the Play access.</p>

      <h2>Security</h2>
      <p>Data travels over HTTPS, Google tokens are encrypted at rest, and database access is limited by row-level security.</p>

      <h2>Children</h2>
      <p>tea4tea isn’t meant for children under 13, and we don’t knowingly collect their data.</p>

      <h2>Changes and contact</h2>
      <p>If this policy changes we’ll update the date above. Questions or requests: <a href={`mailto:${CONTACT_EMAIL}`}>{CONTACT_EMAIL}</a>.</p>
    </LegalPage>
  )
}
