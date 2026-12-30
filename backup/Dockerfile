# The image of the nightly database backup, run by a Cloud Run job: docker build backup
# Nothing in it depends on Google Cloud: any host that runs containers can start it, with the variables of backup.sh.
FROM alpine:3.23
# pg_dump must be of the servers' major version, or newer: the name of the package sets it.
RUN apk add --no-cache age bash curl jq postgresql18-client rclone \
    && adduser -S -u 10001 ramonage
COPY backup.sh /usr/local/bin/
USER ramonage
ENTRYPOINT ["backup.sh"]
