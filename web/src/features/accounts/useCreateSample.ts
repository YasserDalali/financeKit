import { useNavigate } from 'react-router'
import { toast } from 'sonner'
import { $api, queryClient } from '@/api/query'
import { setSelectedAccount } from '@/app/account'
import { errorMessage } from '@/lib/errors'

/** Creates the randomized "Sample portfolio", selects it and opens its Risk page (the tolerance wizard opens there as usual). */
export function useCreateSample(onDone?: () => void) {
  const navigate = useNavigate()
  return $api.useMutation('post', '/api/v1/accounts/sample', {
    onSuccess: (a) => {
      setSelectedAccount(a.id)
      queryClient.invalidateQueries()
      toast.success('Test portfolio created')
      onDone?.()
      navigate(`/accounts/${a.id}/risk`)
    },
    onError: (e) => toast.error(e?.code === 'DATA_UNAVAILABLE' ? 'Test data is still loading, try again in a minute.' : errorMessage(e, 'Could not create the test portfolio.')),
  })
}
