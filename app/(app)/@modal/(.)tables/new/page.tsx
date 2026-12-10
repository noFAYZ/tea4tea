import { BackModal } from '../../../dialogs'
import NewTableBody from '../../../tables/new/body'

export default async function NewTableModal({ searchParams }: { searchParams: Promise<{ app?: string }> }) {
  const { app } = await searchParams
  return (
    <BackModal path="/tables/new" title="Host a table">
      <NewTableBody app={app} />
    </BackModal>
  )
}
