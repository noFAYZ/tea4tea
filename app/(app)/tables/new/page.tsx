import Home from '../../home/page'
import { BackModal } from '../../dialogs'
import NewTableBody from './body'

export const metadata = { title: 'New table · tea4tea' }

// Always a modal: in-app links are intercepted by app/(app)/@modal/(.)tables/new; direct visits and reloads
// land here and get the same modal over Home.
export default async function NewTable({ searchParams }: { searchParams: Promise<{ app?: string }> }) {
  const { app } = await searchParams
  return (
    <>
      <Home searchParams={Promise.resolve({})} />
      <BackModal path="/tables/new" title="Host a table" exit="/home">
        <NewTableBody app={app} />
      </BackModal>
    </>
  )
}
