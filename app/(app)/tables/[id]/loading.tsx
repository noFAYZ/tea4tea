// The table page's own shape, so a click lands on the right layout at once.
export default function Loading() {
  return (
    <main className="page td" aria-busy="true">
      <div className="skel" style={{ height: 20, width: 80, borderRadius: 8 }} />
      <div className="td-grid">
        <div className="skel" style={{ height: 420 }} />
        <div className="skel" style={{ height: 420 }} />
      </div>
    </main>
  )
}
