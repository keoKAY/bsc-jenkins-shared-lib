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