import type { components } from './schema'

/** Shorthand for a schema from the OpenAPI contract: Schema<'AccountResponse'>. */
export type Schema<K extends keyof components['schemas']> = components['schemas'][K]
