'use client'

// Catches failures in signed-in pages (e.g. database unreachable or schema missing) instead of a blank crash.
// Production hides server error messages, so the text below only shows the detail in dev.
export default function AppError({ error, reset }: { error: Error & { digest?: string }; reset: () => void }) {
  return (
    <main className="page">
      <div className="empty">
        <h2>Something spilled</h2>
        <p className="muted">{process.env.NODE_ENV === 'development' ? error.message : 'We couldn’t load this page. Please try again.'}</p>
        <md-filled-button onClick={reset}>Try again</md-filled-button>
      </div>
    </main>
  )
}
