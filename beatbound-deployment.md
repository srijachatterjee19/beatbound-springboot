# BeatBound Deployment Guide

This guide records the deployment completed for the BeatBound Spring Boot API and React frontend on AWS. It includes the setup that was verified and the operational details needed to understand or maintain it. No passwords, GitHub tokens, or AWS credentials are included.

## Deployment overview

- **AWS region:** Asia Pacific (Mumbai), `ap-south-1`
- **EC2 instance:** `beatbound-api` (`i-0aa8f63a02f05cc9d`), Amazon Linux 2023
- **Elastic IP:** `52.66.167.127` (associated with private IP `172.31.13.11`)
- **Public website:** [https://52.66.167.127](https://52.66.167.127)
- **S3 bucket for songs:** `beatbound-songs-srija` in `ap-south-1`
- **Inbound public web ports:** HTTP 80 and HTTPS 443
- **Backend port:** Spring Boot listens on 5001 inside the Docker network. The EC2 security group does not expose port 5001 publicly; Nginx proxies `/api/` requests to it.
- **Database and cache:** PostgreSQL and Redis are part of the EC2-hosted deployment; no RDS instance was created during this setup.

### 1. Prepared AWS access and the EC2 instance

1. Confirmed the AWS region was `ap-south-1` (Mumbai).
2. Used an EC2 instance named `beatbound-api` running Amazon Linux 2023.
3. Enabled browser-based EC2 Instance Connect so we could administer the instance without downloading an SSH key.
4. Configured the instance’s security group (`beatbound-api-sg`) for public web traffic on TCP 80 and 443. SSH access was restricted to the user’s IP and the AWS EC2 Instance Connect prefix list.
5. Attached an instance role that lets the server access the song objects in the S3 bucket. The application uses the AWS role rather than storing long-lived AWS access keys on the server.

### 2. Retrieved and ran the application

1. Cloned the private GitHub backend repository `srijachatterjee19/beatbound-backend-springboot` onto the EC2 instance using HTTPS authentication. The GitHub token was entered at the hidden Git password prompt and is not part of this document.
2. Built and ran the Spring Boot backend and its supporting services with Docker on the instance.
3. Built the React frontend into a local Docker image named `beatbound-frontend`.
4. Put Nginx in front of the frontend and backend. Nginx serves the React application, sends `/api/` traffic to the backend container at `http://backend:5001`, serves ACME certificate challenges, and redirects ordinary HTTP requests to HTTPS.
5. Kept the backend reachable through the internal Docker network and removed the public security-group rule for port 5001. The website is public; the raw backend port is not.

### 3. Configured HTTPS

HTTPS uses a Let’s Encrypt short-lived certificate issued for the server’s public IP address. At first, the certificate and Nginx configuration used the instance’s changing public IPv4 address. The certificate was then reissued for the Elastic IP and Nginx was updated to use that certificate.

Relevant instance paths:

- Nginx config: `/home/ec2-user/beatbound-deploy/nginx.conf`
- ACME webroot: `/home/ec2-user/certbot/www`
- Let’s Encrypt certificate storage: `/home/ec2-user/letsencrypt`
- Current certificate files:
  - `/home/ec2-user/letsencrypt/live/52.66.167.127/fullchain.pem`
  - `/home/ec2-user/letsencrypt/live/52.66.167.127/privkey.pem`

A systemd timer named `beatbound-certbot-renew.timer` runs certificate renewal twice daily. We manually started the renewal service and verified it returned `success`, the timer was `active`, and Nginx configuration passed its syntax check. The issued IP certificate displayed an expiry of **4 December 2026** when it was created; renewal is required well before expiry.

### 4. Assigned the Elastic IP

1. Allocated Elastic IP `52.66.167.127` in region `ap-south-1`.
2. Associated it with `beatbound-api` and its primary private IP `172.31.13.11`. AWS disassociated the prior dynamic public IPv4 as part of this association.
3. Issued a new HTTPS certificate for `52.66.167.127`.
4. Replaced the old IP in the host Nginx config. Because the config is bind-mounted into the running container, we recreated the frontend Nginx container so it picked up the replaced config file.
5. Opened the new HTTPS URL and confirmed the BeatBound catalog rendered.

## Nginx routing

The Nginx configuration has two server blocks:

- **Port 80:** allows `/.well-known/acme-challenge/` for certificate renewal; redirects other requests to `https://$host`.
- **Port 443:** uses the IP certificate, serves the React build, falls back to `index.html` for frontend routes, and proxies `/api/` to `http://backend:5001`. Response buffering is disabled for API streaming.

The deployed config is on the EC2 instance at `/home/ec2-user/beatbound-deploy/nginx.conf`. It should contain the current IP `52.66.167.127` in `server_name` and in the certificate paths.

## Verification performed

- AWS Elastic IP list showed `52.66.167.127` associated with instance `i-0aa8f63a02f05cc9d` and private address `172.31.13.11`.
- Nginx configuration test succeeded after the container was recreated.
- `curl` to `https://52.66.167.127/` returned `HTTP/1.1 200 OK` with normal certificate verification enabled.
- The proxied API request `https://52.66.167.127/api/music/songs?page=0&size=1` returned HTTP 200.
- The site displayed the BeatBound catalog in a browser.
- The certificate renewal service completed successfully and its timer was active.

## Useful operating commands

Run these from EC2 Instance Connect after logging in as `ec2-user`.

Check containers:

```bash
sudo docker ps
```

Check or reload Nginx:

```bash
sudo docker exec beatbound-frontend nginx -t
sudo docker exec beatbound-frontend nginx -s reload
```

Check the renewal timer and last service result:

```bash
systemctl is-active beatbound-certbot-renew.timer
systemctl show beatbound-certbot-renew.service -p Result --value
systemctl list-timers beatbound-certbot-renew.timer --no-pager
```

Run renewal once manually:

```bash
sudo systemctl start beatbound-certbot-renew.service
systemctl show beatbound-certbot-renew.service -p Result --value
```

If the host-side Nginx config is replaced (for example, edited with `sed -i`), recreate the frontend container to ensure the bind mount uses the new file:

```bash
sudo docker rm -f beatbound-frontend
sudo docker run -d --name beatbound-frontend --restart unless-stopped \
  --network beatbound-backend-springboot_default \
  -p 80:80 -p 443:443 \
  -v /home/ec2-user/beatbound-deploy/nginx.conf:/etc/nginx/conf.d/default.conf:ro \
  -v /home/ec2-user/certbot/www:/var/www/certbot:ro \
  -v /home/ec2-user/letsencrypt:/etc/letsencrypt:ro \
  beatbound-frontend
```

Check the public website and proxied API:

```bash
curl -sSI https://52.66.167.127/
curl -sS -o /dev/null -w 'API HTTP %{http_code}\n' \
  'https://52.66.167.127/api/music/songs?page=0&size=1'
```

## Cost and cleanup

The Elastic IP is allocated and attached to the running EC2 instance. AWS charges for public IPv4 addresses; the earlier estimate discussed was about **US$0.005 per hour** (roughly **US$3.60 for a 30-day month**, before taxes or other billing considerations). Review the current AWS bill/pricing for the authoritative amount. The user intends to keep the IP for about two months and then release it.

To stop Elastic IP charges when it is no longer needed, go to **EC2 → Network & Security → Elastic IPs**, disassociate it if required, then release the address. Releasing it removes the static address; the old URL will stop working and any certificate for that IP will no longer be useful. Do not release the Elastic IP while relying on the current URL.

## Important follow-ups and limits

- Save this guide alongside the deployment files on the instance or in the project repository if a durable copy there is desired. This copy records the steps but is not committed to GitHub.
- The current direct-IP HTTPS certificate is short-lived. Keep the renewal timer working and verify it periodically. A domain with a conventional domain certificate would be a more durable public endpoint than a raw IP certificate.
- No DNS name was configured in this deployment.
- This document does not include the private GitHub token, AWS credentials, or secret environment-variable values. Keep application secrets outside source control and out of this guide.
- The catalog page loaded and the sample API request succeeded. Some catalog entries showed “No audio file for this song yet”; audio playback for every entry was not independently verified.
