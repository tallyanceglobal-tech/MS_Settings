pipeline {
    agent any

    options {
        disableConcurrentBuilds()
        timeout(time: 30, unit: 'MINUTES')
    }

    stages {
        stage('Build & deploy') {
            steps {
                sh 'docker compose -f docker-compose.prod.yml up -d --build'
            }
        }

        stage('Health check') {
            steps {
                sh '''
                    for i in $(seq 1 30); do
                        # Login form config is public and returns 200 when the app is serving traffic.
                        # The unauthenticated /ui-config list returns 401, which curl -f treats as down.
                        if curl -fs "http://ms-settings:7070/api/external/v1/ui-config?entityName=USER_LOGIN" > /dev/null; then
                            echo "Backend is up"
                            exit 0
                        fi
                        sleep 5
                    done
                    echo "Backend did not respond"
                    docker logs --tail 80 ms-settings
                    exit 1
                '''
            }
        }
    }

    post {
        always {
            sh 'docker image prune -f'
        }
    }
}
