'use client'

// Any failed page (network blip, Supabase hiccup) gets a retry instead of Next's crash screen.
export default function Error({ error, reset }: { error: Error; reset: () => void }) {
  return (
    <main className="page">
      <div className="empty">
        <h2>Something went wrong</h2>
        <p className="muted">{error.message || 'Please try again.'}</p>
        <md-filled-button onClick={reset}>Try again</md-filled-button>
      </div>
    </main>
  )
}
