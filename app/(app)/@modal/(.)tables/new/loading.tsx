import { BackModal } from '../../../dialogs'

// Without this the group's page skeleton (app/(app)/loading.tsx) fills the modal slot and flashes a full page over Home.
export default function Loading() {
  return (
    <BackModal path="/tables/new" title="Host a table">
      <div className="host" aria-busy="true">
        <div className="skel" style={{ height: 88, borderRadius: 24 }} />
        <div className="skel" style={{ height: 220, borderRadius: 24 }} />
        <div className="skel" style={{ height: 64, borderRadius: 22 }} />
      </div>
    </BackModal>
  )
}
