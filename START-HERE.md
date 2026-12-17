# Start Here

Ye steps isi order mein karo. Step 1-5 sirf ek baar karne hain.

## Step 1: Tools install karo (sab free)

Git, Java 21 (Temurin), Maven, Node.js 24 LTS, VS Code, aur containers ke liye Docker Engine (WSL2),
Podman ya Rancher Desktop. Agent ke liye VS Code mein GitHub Copilot chahiye; free plan ki monthly limit
hoti hai, apne account mein check karo.

```
git --version
java -version
mvn -version
node -v
docker version
```

## Step 2: GitHub par repo banao (admin account)

- Naam: `smart-ecommerce-microservices`
- **Public**
- README, .gitignore, license: kuch bhi add **mat** karo (repo khali rahe)

## Step 3: Files daalo aur pehla push karo (admin account)

```
git clone https://github.com/YOUR_USERNAME/smart-ecommerce-microservices.git
```

Zip ko is folder ke andar extract karo, taaki `START-HERE.md` aur `.github` seedha repo root mein dikhen.
Phir `.github/CODEOWNERS` mein `@YOUR_ADMIN_USERNAME` ko apne username se badlo (teeno lines).

```
cd smart-ecommerce-microservices
git switch -c master
git add .github .githooks .gitattributes .gitignore docs README.md START-HERE.md
git update-index --chmod=+x .githooks/pre-push
git commit -m "chore: add governance, CI/CD and phase prompts"
git push -u origin master
git switch -c development
git push -u origin development
```

GitHub ke **Actions** tab mein dekho ki CI green ho. Abhi code nahi hai, isliye backend/frontend jobs skip honge.

## Step 4: GitHub settings aur rulesets

[docs/git-workflow.md](docs/git-workflow.md) ke section 2 aur 3 poore karo.

## Step 5: Agent account aur test

1. Agent ke liye doosra GitHub account banao aur repo mein collaborator (**Write**) add karo.
   Us account se invite accept karo.
2. Development wali machine par Git ko usi account se login karo, aur us account se alag folder mein clone karo.
   Windows mein purana login Credential Manager se hatana pad sakta hai.
3. Us clone mein: `git config core.hooksPath .githooks`
4. [docs/git-workflow.md](docs/git-workflow.md) ke section 5 wale tests chalao. Sab pass hone ke baad hi aage badho.

## Step 6: Development shuru karo (Phase 1)

VS Code mein agent wala clone kholo, Chat mein agent dropdown se
**E-Commerce Microservices Developer** chuno, aur ye bhejo:

```
START PROJECT. Follow docs/phase-prompts/Phase_1_Prompt_-_Repository_Bootstrap.md
```

## Har phase ka cycle

1. Agent `development` se feature branch banata hai, code, build, test, commit aur push karta hai.
2. Agent PR kholta hai aur ruk jata hai.
3. Aap (admin) PR mein changes aur CI dekho.
4. Theek ho to GitHub par admin account se merge karo (ya agent ko `APPROVE MERGE` do, agar PR par aapka approval ho chuka hai).
5. Agle phase ka message bhejo, usi format mein:
   `Follow docs/phase-prompts/Phase_2_Prompt_-_Shared_Contracts.md`

Order: 1 → 17, ek baar mein ek. List: `docs/phase-prompts/00_Phase_Index.md`

## Release (master)

Jab `development` stable ho: GitHub par `development` → `master` PR banao aur admin account se merge karo.
CD chalega aur `production` approval maangega. Docker images tabhi banengi jab Dockerfiles hon (Phase 13 ke baad).
