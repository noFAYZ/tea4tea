// Shown instantly on navigation while the server renders the page.
export default function Loading() {
  return (
    <main className="page" aria-busy="true">
      <div className="skel" style={{ height: 52, width: 320, justifySelf: 'center', borderRadius: 999 }} />
      <div className="skel" style={{ height: 180 }} />
      <div className="skel" style={{ height: 120 }} />
    </main>
  )
}
