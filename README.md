## NOTE 
This is the jenkins shared library for bsc class. 

Goal of using library 
- To make jenkins pipeline reusable 


gh = github 
glab = gitlab 

gh auth login 
Access Token Classic : repo,workflow,read:org 

```bash 
git init 
git add . 
git commit -m "first commit " 
git push -u origin branch-name 

```

Relax the Jenkins's content security policy, or the report show now styling 


Manage Jenkins -> Script Console: 
```bash
System.setProperty("hudson.model.DirectoryBrowserSupport.CSP",
  "sandbox allow-same-origin; default-src 'none'; img-src 'self' data:; style-src 'self' 'unsafe-inline';")
  ```

```
Attempting to resolve main as a branch
11:43:42 Jenkins-Imposed API Limiter: Current quota for Github API usage has 49 remaining (1 over budget). Next quota of 60 in 55 min. Sleeping for 5 min 1 sec.
11:43:42 Jenkins is attempting to evenly distribute GitHub API requests. To configure a different rate limiting strategy, such as having Jenkins restrict GitHub API requests only when near or above the GitHub rate limit, go to "GitHub API usage" under "Configure System" in the Jenkins settings.
```