def call(Map config = [:]){
    def imageName = config.imageName
    def dockerfile = config.dockerfile ?: "Dockerfile" // demo.Dockerfile
    def template = config.template // react.Dockerfile, spring.Dockerfile

    if(!imageName){
        error "Docker Image Name is Required!!! ❌" 
    }
    // if the dockerfile doesn't exist , we create one for them 
    if(!fileExists(dockerfile) && template){
        def content = libraryResource("docker/${template}")
        // create a dockerfile 
        writeFile(
            file: dockerfile, 
            text: content 
        )
    }
    //def fullImage = "${imageName}:1.0.${env.BUILD_NUMBER}"
    sh """
    docker build -t ${imageName} -f ${dockerfile} .
    """
    return imageName 
}