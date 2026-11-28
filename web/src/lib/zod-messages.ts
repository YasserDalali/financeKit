import { z } from 'zod'

/** Plain-language form messages for the generated Zod schemas (Zod's defaults are technical). */
z.config({
  customError: (issue) => {
    if (issue.code === 'invalid_format' && issue.format === 'email') return 'Enter a valid email address.'
    if (issue.code === 'too_small' && issue.origin === 'string')
      return issue.minimum === 1 ? 'This field is required.' : `Use at least ${issue.minimum} characters.`
    if (issue.code === 'too_big' && issue.origin === 'string') return `Use at most ${issue.maximum} characters.`
    return undefined
  },
})
