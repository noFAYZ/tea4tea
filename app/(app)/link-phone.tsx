import { Icon } from '@/app/icons'

// ponytail: APK served from /public until the app is on Google Play; set NEXT_PUBLIC_ANDROID_APP_URL then.
const APP_URL = process.env.NEXT_PUBLIC_ANDROID_APP_URL || '/tea4tea.apk'

/** Download button for the Android app. Signing in there registers the phone; no codes. */
export default function GetApp() {
  return (
    <div className="row">
      <md-filled-tonal-button href={APP_URL} has-icon>
        <Icon slot="icon" name="android" />
        Get the Android app
      </md-filled-tonal-button>
    </div>
  )
}
