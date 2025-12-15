pipeline {
  agent {
    kubernetes {
yaml '''
apiVersion: v1
kind: Pod
spec:
  containers:
  - name: maven
    image: maven:3.9.9-eclipse-temurin-21
    command: ['sleep']
    args: ['infinity']
    volumeMounts:
    - name: maven-repo
      mountPath: /root/.m2
  volumes:
    - name: maven-repo
      persistentVolumeClaim:
        claimName: maven-repo-pvc
'''
    }
  }

  stages {
    stage ('init') {
      steps {
        container('maven') {
          sh 'git config --global http.sslVerify false'
        }
      }
    }
    stage ('clone') {
      steps {
        echo 'Git clone!!'
        container('maven') {
          checkout scm
        }
      }
    }
    stage('build') {
      steps {
        echo 'Build step!'
        container('maven') {
          sh 'mvn clean install'
        }
      }
    }
  }
}
