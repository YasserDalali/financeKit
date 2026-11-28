export { seeded } from './series'
import { hashSymbol, seeded } from './series'
export const rnd = (key: string) => seeded(hashSymbol(key))
