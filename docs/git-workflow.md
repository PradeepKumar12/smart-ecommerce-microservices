# Git Workflow, Branch Rules aur CI/CD

## Flow

```
feature/phase-XX-*  --PR-->  development  --PR (release)-->  master  -->  CD (Docker images)
```

| Branch | Commit / push | Merge | Delete |
|---|---|---|---|
| `feature/*`, `fix/*`, `test/*`, `ci/*`, `docs/*` | Bina approval | PR se development mein | Sirf aapke kehne par |
| `development` | Approval zaroori | PR + admin approval + CI pass | Sirf admin |
| `master` | Sirf admin | Sirf admin | Sirf admin |

Har phase / kaam ke liye latest `development` se naya branch banega.

## 0. Pehle ye padho (limitations)

1. **Plan:** GitHub Free mein rulesets sirf **public** repo par milte hain. Private repo ke liye GitHub Pro / Team (paid) chahiye.
   Free-only rule ke hisaab se repo public rakho. Public karne se pehle check karo ki koi secret commit na hua ho.
2. **Admin aur agent ek hi account:** agar agent aapke admin login se push karta hai, to GitHub usko admin hi maanega
   aur saare rules bypass ho sakte hain. Server side se rokne ke liye agent ko **alag GitHub account** do,
   jiska role collaborator (Write) ho, aur us machine par usi account se login ho.
3. Feature branch par GitHub koi approval nahi maangta. `development` par local commit ko GitHub control nahi kar
   sakta; wahan approval agent file ke rule se aur PR review se hota hai.
4. "Admin" matlab personal repo mein owner. Organization repo mein jisko bhi Admin role doge, wo sab bypass kar sakta hai.

## 1. Ek baar ka setup

Repo banane, pehla commit karne aur `development` branch banane ke steps [START-HERE.md](../START-HERE.md) mein hain.
Wo steps **rulesets lagane se pehle** karo.

## 2. Repository settings

**Settings → General**
- Default branch: `development` (naye PR apne aap development par khulenge)
- "Automatically delete head branches": OFF

**Settings → Collaborators**
- Baaki sab (agent account bhi): **Write**. Kisi ko Admin mat do.
- Personal repo mein collaborator ko admin mil hi nahi sakta; owner hi admin hai.

**Settings → Actions → General**
- Workflow permissions: **Read repository contents**
- "Allow GitHub Actions to create and approve pull requests": OFF

**Settings → Environments → New environment `production`**
- Required reviewers: admin
- Deployment branches: sirf `master`
- Free plan par ye protection sirf public repo mein chalta hai.

## 2b. Public repo security (ye bhi ON karo)

- **Settings → Advanced Security** (ya "Code security"): Secret scanning aur **Push protection** ON,
  Dependabot alerts ON.
- **Settings → Actions → General → Fork pull request workflows from contributors:**
  "Require approval for all external contributors".
- Admin aur agent dono accounts par **2FA** ON.
- Public repo ka code koi bhi dekh aur fork kar sakta hai, aur PR khol sakta hai. Merge ke rules wahi rahenge.

## 3. Rulesets

**Settings → Rules → Rulesets → New ruleset → Import a ruleset**, aur ye do files import karo:

- `.github/rulesets/master.json`
- `.github/rulesets/development.json`

Import ke baad **zaroor check karo**: Enforcement = Active, Bypass list = "Repository admin" (Always allow).
Agar bypass list khali aaye to haath se add karo.

| Rule | master | development |
|---|---|---|
| Restrict deletions | ON | ON |
| Block force pushes | ON | ON |
| Restrict updates (sirf bypass wale push kar sakte) | ON | OFF |
| Require pull request, 1 approval, Code Owner review | ON | ON |
| Dismiss stale approvals, resolve conversations | ON | ON |
| Require status check `ci-success`, branch up to date | ON | ON |
| Bypass | Repository admin | Repository admin |

- Admin "Always allow" bypass mein hai, isliye wo master par seedha commit/push kar sakta hai.
  Agar chahte ho ki admin bhi PR se hi kare, to bypass mode "For pull requests only" kar do.
- `ci-success` check list mein tabhi dikhega jab CI kam se kam ek baar chal chuka ho.
- Admin apna khud ka PR approve nahi kar sakta; wo bypass se merge karega.

### Jo GitHub enforce NAHI karta (sirf agent file ka rule hai)

- Feature branch ka delete aur force push
- Branch naming (`feature/...`)
- Tags par koi rule nahi (project abhi tags use nahi karta)

## 4. CI/CD

**CI** (`ci.yml`): `development`/`master` ke PR aur development + working branches ke push par.
Backend `mvn clean verify`; frontend `npm ci`, lint, test, build. Jo folder abhi nahi bana wo skip hota hai.
Committed `.env` file mili to fail. Frontend mein `lint` aur `test` scripts hone chahiye.

**CD** (`cd.yml`): `master` par push hone par pehle CI, phir `production` approval, phir Docker images
`ghcr.io` par push. Kisi cloud par deploy nahi hota. Dockerfile na ho to publish skip hota hai.
Expected paths (Phase 13): `services/<name>/Dockerfile` (build context = repo root), `frontend/Dockerfile`
(context = `frontend/`).

**Free limits** (change ho sakti hain, khud verify karo): public repo mein standard runners free hain.
Private repo mein GitHub Free par 2,000 minutes/month aur 500 MB artifact/package storage.
Source: https://docs.github.com/en/billing/concepts/product-billing/github-actions

## 5. Test karo (agent / non-admin account se)

| Try karo | Expected |
|---|---|
| `git push origin feature/test` | Chalega |
| `ALLOW_PROTECTED_PUSH=yes git push origin development` (naya commit) | GitHub reject karega |
| `ALLOW_PROTECTED_PUSH=yes git push origin master` | GitHub reject karega |
| `ALLOW_PROTECTED_PUSH=yes git push origin --delete development` | GitHub reject karega |
| master par PR merge | Button blocked |

Ye test hone tak setup ko verified mat maano. `--delete` wala test admin account se kabhi mat chalana.

## Windows note

PowerShell mein: `$env:ALLOW_PROTECTED_PUSH="yes"; git push origin development; Remove-Item Env:ALLOW_PROTECTED_PUSH`
