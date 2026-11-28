import { fmt } from '@/components/charts/format'

/** Display names for the data sources and cached resources the API reports by id. */
const SOURCES: Record<string, string> = { tiingo: 'Tiingo', sec: 'SEC', finnhub: 'Finnhub', fmp: 'FMP', fred: 'FRED', bls: 'BLS', comtrade: 'UN Comtrade', french: 'Ken French', worldbank: 'World Bank', imf: 'IMF', oecd: 'OECD', yahoo: 'Yahoo', alpaca: 'Alpaca', bea: 'BEA', treasury: 'US Treasury', nyfed: 'NY Fed' }

/** "sec" → "SEC", "tiingo" → "Tiingo"; unknown ids are capitalised. */
export const sourceName = (id: string) => SOURCES[id.toLowerCase()] ?? id.charAt(0).toUpperCase() + id.slice(1)

/** "us_macro" → "US macro", "fund_holdings" → "Fund holdings". */
export const resourceName = (r: string) => fmt.label(r).replace(/^Us /, 'US ')
