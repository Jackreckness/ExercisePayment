// Builds and deploys all four applications. The same images go to test and then, after a
// manual approval, to production.
pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
    }

    environment {
        REGISTRY = 'registry.example.com/payments'
        TAG = "${env.GIT_COMMIT.take(12)}"
        // Each application gets its own image from the shared Dockerfile.
        MODULES = 'payment-service notification fraud-screening ledger'
    }

    stages {
        // 1. Build
        stage('Build') {
            steps {
                sh './gradlew --no-daemon clean assemble'
            }
        }

        // 2. Test
        stage('Test') {
            // Unit and integration tests. Testcontainers needs Docker on the agent.
            steps {
                sh './gradlew --no-daemon test'
            }
            post {
                always {
                    junit '**/build/test-results/test/*.xml'
                }
            }
        }

        // 3. Static analysis
        stage('Static analysis') {
            steps {
                echo 'Placeholder: static analysis, e.g. SonarQube'
            }
        }

        // 4. Dependency scan
        stage('Dependency scan') {
            steps {
                echo 'Placeholder: dependency scan, e.g. OWASP'
            }
        }

        // 5. Build image
        stage('Build image') {
            when { branch 'main' } // Or 'release/*' if using release branches.
            steps {
                sh 'for m in $MODULES; do docker build --build-arg MODULE=$m -t $REGISTRY/$m:$TAG .; done'
            }
        }

        // 6. Image scan
        stage('Image scan') {
            when { branch 'main' }
            steps {
                echo 'Placeholder: image scan, e.g. trivy image, failing on HIGH or CRITICAL'
            }
        }

        // 7. Push image
        stage('Push image') {
            when { branch 'main' }
            steps {
                withCredentials([usernamePassword(credentialsId: 'registry-push',
                        usernameVariable: 'REGISTRY_USER', passwordVariable: 'REGISTRY_PASSWORD')]) {
                    sh '''
                        echo "$REGISTRY_PASSWORD" | docker login registry.example.com --username "$REGISTRY_USER" --password-stdin
                        for m in $MODULES; do docker push $REGISTRY/$m:$TAG; done
                    '''
                }
            }
        }

        // 8. Deploy to test
        stage('Deploy to test') {
            when { branch 'main' }
            steps {
                deploy('test')
            }
        }

        // 9. Deploy to prod
        stage('Deploy to prod') {
            when { branch 'main' }
            steps {
                timeout(time: 24, unit: 'HOURS') {
                    input message: 'Deploy this build to production?', ok: 'Deploy'
                }
                deploy('prod')
            }
        }
    }
}

// Points the overlay at the images built by this run, applies it and waits for the rollouts.
def deploy(String environment) {
    withKubeConfig(credentialsId: "kubeconfig-payments-${environment}") {
        dir("k8s/overlays/${environment}") {
            sh 'for m in $MODULES; do kustomize edit set image $m=$REGISTRY/$m:$TAG; done'
            sh 'kubectl apply -k .'
        }
        sh "for m in \$MODULES; do kubectl -n payments-${environment} rollout status deployment/\$m --timeout=5m; done"
    }
}
