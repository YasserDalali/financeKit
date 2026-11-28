# Risk tolerance wizard

Status: design, 2026-11-22. One short wizard per account. It turns a person's answers into numbers the app can compare with the account's real risk: volatility, maximum drawdown, correlation and concentration.

This is a planning aid, not investment advice or a suitability test.

## Why two scores

Risk tolerance has two parts that people mix up. **Willingness** is how much loss you can stomach. **Capacity** is how much loss your life can absorb: how soon you need the money, how steady your income is, how big this account is next to everything else you own. A person can feel calm about a 40 % drop and still be unable to afford one.

The wizard measures both. The lower one governs, because the cautious part of you should win a disagreement. If the two scores differ by a lot, the result says which one is lower and why.

The question style follows what the research on risk-tolerance scales found. The Grable and Lytton scale, built from more than 100 candidate items and cut to 13, showed that situational questions ("what would you do if...") measure risk tolerance better than one direct "how risky are you?" question, and that it has several parts (investment risk, comfort and experience, speculation). The questions below are original, not copies of that scale. They ask about situations, past behaviour and trade-offs, and they add the capacity questions that willingness scales leave out. Check the final wording and weights with a financial planner before you rely on the scores. I have not validated them statistically.

## The questions (15, about four minutes)

Each answer has points from 0 (least tolerant) to 4 (most tolerant). Part A scores capacity. Parts B and C score willingness.

### Part A: capacity (what this account can afford)

| # | Question | Answers (points) |
|---|---|---|
| A1 | When will you first need to take money out of this account? | under 2 years (0), 2 to 5 (1), 5 to 10 (2), 10 to 20 (3), over 20 (4) |
| A2 | How would you cover a sudden expense of 3 months of living costs? | I would have to sell investments (0), I would borrow (1), I would use savings that cover part of it (2), savings cover it fully (3), savings cover it and I still keep a cushion (4) |
| A3 | How stable is your income over the next 5 years? | I may lose it soon (0), it varies a lot (1), mostly stable (2), stable (3), stable and likely to grow (4) |
| A4 | What share of everything you own does this account hold? | over 75 % (0), 50 to 75 % (1), 25 to 50 % (2), 10 to 25 % (3), under 10 % (4) |
| A5 | How many people depend on this money or your income? | several, and this money matters to them (0), one or two (1), one, partly (2), none, but I have commitments (3), none (4) |
| A6 | Will you withdraw regularly from this account? | most of it soon (0), a large part each year (1), a small part each year (2), only rarely (3), never, it only grows (4) |

### Part B: willingness (what you can stomach)

| # | Question | Answers (points) |
|---|---|---|
| B1 | The account is worth 10,000. At which loss would you sell everything? | at 5 % loss (0), 10 % (1), 20 % (2), 30 % (3), I would hold even at 40 % or more (4) |
| B2 | Think of the last big market fall you lived through. What did you do? | sold everything (0), sold some (1), did nothing but felt sick (2), did nothing and stayed calm (3), bought more (4). *If you have never invested, choose "never invested"; it scores 1 and counts as less reliable.* |
| B3 | Choose one. A sure gain of 5 %, or an even chance of +20 % or -5 %? | sure 5 % (0), the even chance (4) |
| B4 | Choose one. A sure gain of 5 %, or an even chance of +35 % or -15 %? | sure 5 % (0), the even chance (4) |
| B5 | Choose one. A sure gain of 5 %, or an even chance of +60 % or -30 %? | sure 5 % (0), the even chance (4) |
| B6 | Your portfolio drops 15 % in one month with no news. How do you feel? | I panic (0), I worry a lot (1), I worry a little (2), I accept it as normal (3), I see a chance to buy (4) |
| B7 | How often do you check your balance when markets are falling? | many times a day (0), daily (1), weekly (2), monthly (3), rarely (4) |

B3 to B5 form a ladder. Count the "even chance" answers (0 to 3). The ladder points are 0, 1, 3 and 4 for a count of 0, 1, 2 and 3. A chain such as "no, yes, no" is inconsistent and is flagged.

### Part C: what you want from the account

| # | Question | Answers (points) |
|---|---|---|
| C1 | What matters most for this account? | keep what I have (0), income with little loss (1), balanced (2), growth with some losses (3), highest growth, large swings are fine (4) |
| C2 | Compared with people you know, how much risk do you take with money? | much less (0), less (1), the same (2), more (3), much more (4) |

C1 and C2 count toward willingness. They are weak on their own, so they carry less weight (see scoring).

## Scoring

```text
capacity    = mean(A1..A6) / 4 * 100                         # 0 to 100
willingness = (mean(B1,B2,B6,B7) * 0.5                        # behaviour and feelings
             + ladderPoints * 0.3                             # trade-offs (B3 to B5)
             + mean(C1,C2)   * 0.2) / 4 * 100                 # stated preference
tolerance   = min(capacity, willingness)
```

Time and cash cushion matter most for capacity. If A1 or A2 scores 0, capacity is capped at 40, whatever the other answers say. An account you must spend within two years cannot take much risk, however brave you are.

| Tolerance score | Band | Maximum acceptable drawdown | Target volatility (annual) |
|---|---|---|---|
| 0 to 20 | Very low | 8 % | 5 % |
| 21 to 40 | Low | 14 % | 8 % |
| 41 to 60 | Moderate | 22 % | 12 % |
| 61 to 80 | Moderate to high | 32 % | 16 % |
| 81 to 100 | High | 45 % | 21 % |

The drawdown and volatility values are starting points that I chose. They are the numbers the app compares with the account, so they live in configuration and you can tune them. For scale: the broad US stock market fell about a third in early 2020 and about a quarter in 2022 (check the exact figures in your own price data).

Limits per band. They are my starting points, kept in configuration:

| Band | Average correlation | ETF overlap | Largest holding | Top 3 holdings |
|---|---|---|---|---|
| Very low | 0.60 | 40 % | 10 % | 25 % |
| Low | 0.60 | 40 % | 15 % | 35 % |
| Moderate | 0.70 | 50 % | 20 % | 45 % |
| Moderate to high | 0.80 | 60 % | 25 % | 55 % |
| High | 0.85 | 70 % | 35 % | 70 % |

### Consistency checks

The wizard flags these, shows a short note and lets the person change the answer:
- B1 says "hold at 40 %" but B2 says "sold everything" in the last fall. Behaviour usually beats the stated answer, so the result uses the lower of the two for B1.
- The B3 to B5 ladder has a gap (for example takes the harder bet but refuses the easier one).
- Capacity is more than 30 points above willingness, or the other way round. The result names the lower score as the limit.
- Most answers are the same option. The check looks only at questions with five or more options, because the two-choice bets always repeat. Treat the result as low confidence.

## How the app uses it

The result is stored per account. The risk page then shows a **fit** card next to the usual risk numbers:

| Account metric | Compared with |
|---|---|
| annualised volatility (from price history) | target volatility |
| maximum drawdown and current drawdown | maximum acceptable drawdown |
| 95 % one-year loss from the Monte Carlo run | maximum acceptable drawdown |
| average pairwise correlation | the band limit in the table below |
| ETF overlap | the band limit in the table below |
| largest single holding and top-3 weight | the band limits in the table below |

The card says "within", "near" or "above" your tolerance for each row. "Near" means above 90 % of the limit and up to the limit. The card also names the limiting score (capacity or willingness). If a metric cannot be computed (a stale or missing input), the row says so instead of guessing. With fewer than two funds the overlap row shows "fewer than two funds".

The wizard asks again after twelve months (`reviewDueAt`). A person who has a big life change, such as a new job or retirement, retakes it from the account header. There is no separate life-event flow yet. The questionnaire has a version number. A stored profile keeps the version it used, so changing the questions never rewrites old results.

## Interface

| Operation | Purpose |
|---|---|
| `GET /api/v1/risk-profile/questionnaire` | the current questions, answers and version (same for everyone) |
| `PUT /api/v1/accounts/{accountId}/risk-profile` | save answers; returns the computed profile |
| `GET /api/v1/accounts/{accountId}/risk-profile` | the stored profile, or 404 if the wizard has not been done |
| `GET /api/v1/accounts/{accountId}/risk-fit` | the comparison table above, with `dataNotices` for stale inputs |

`RiskProfile` fields: `questionnaireVersion`, `answers`, `capacityScore`, `willingnessScore`, `toleranceScore`, `limitedBy` (`CAPACITY` or `WILLINGNESS`), `band`, `maxDrawdown`, `targetVolatility`, `flags[]`, `completedAt`. Profiles belong to the account, so they follow the same ownership rule as other account data: another user's account returns 404.
