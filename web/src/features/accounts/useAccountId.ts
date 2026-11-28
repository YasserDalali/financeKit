import { useParams } from 'react-router'

export const useAccountId = () => Number(useParams().id)
export const useSymbol = () => (useParams().symbol ?? '').toUpperCase()
