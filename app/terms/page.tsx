import { CONTACT_EMAIL, LegalPage } from '../legal'

export const metadata = { title: 'Terms of service · tea4tea' }

export default function Terms() {
  return (
    <LegalPage title="Terms of service">
      <p className="lede">By using tea4tea you agree to these terms. Keep it simple: test honestly, host apps you own, and be kind at the table.</p>

      <h2>Your account</h2>
      <p>You need to be at least 13 and give accurate details. You’re responsible for what happens under your account. You can delete it anytime in Settings.</p>

      <h2>Credits</h2>
      <ul>
        <li>Credits pay for tester seats (1 credit = 1 seat) and are earned by completing verified tests (+1 per test).</li>
        <li>Credits have no cash value and can’t be transferred or withdrawn.</li>
        <li>Purchased credits are non-refundable except where the law requires otherwise.</li>
        <li>Deleting a table returns credits only for seats nobody took. Deleting your account forfeits your credits.</li>
      </ul>

      <h2>Testing fairly</h2>
      <ul>
        <li>Testers: opt in with the Google account you gave, install from Google Play, and keep the app for the full 14 days.</li>
        <li>Hosts: only add apps you own or are allowed to publish, and add your testers to the closed test.</li>
        <li>No faking installs, tampering with verification, multiple accounts to farm credits, or apps that are harmful or break Google Play’s policies.</li>
      </ul>
      <p>We may remove tables, credits or accounts that break these rules.</p>

      <h2>Google Play</h2>
      <p>tea4tea isn’t affiliated with Google. Meeting Google Play’s testing requirements helps, but we can’t guarantee Google will approve your app for production. You remain responsible for following Google Play’s policies.</p>

      <h2>The service</h2>
      <p>tea4tea is provided “as is”. We work to keep it running and your data safe, but we can’t promise it will always be available or error-free. To the extent the law allows, we aren’t liable for indirect or consequential losses, and our total liability is limited to what you paid us in the past 12 months.</p>

      <h2>Changes</h2>
      <p>We may update these terms; we’ll change the date above, and continuing to use tea4tea means you accept the update.</p>

      <h2>Contact</h2>
      <p><a href={`mailto:${CONTACT_EMAIL}`}>{CONTACT_EMAIL}</a></p>
    </LegalPage>
  )
}
