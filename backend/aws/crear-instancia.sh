#!/usr/bin/env bash
# Crea la infraestructura en AWS (pensado para la terminal del AWS Academy Learner Lab o CloudShell,
# que ya tienen el AWS CLI con permisos): Security Group, instancia EC2 Ubuntu 24.04 y Elastic IP.
# Se puede volver a ejecutar: reutiliza lo que ya exista con el mismo nombre.
#
# Uso:  MI_IP=186.79.104.78 bash crear-instancia.sh      (MI_IP = tu IP pública, para permitir SSH solo desde ella)
set -euo pipefail
export AWS_DEFAULT_REGION="${AWS_DEFAULT_REGION:-us-east-1}"
MI_IP="${MI_IP:?Define MI_IP con tu IP pública (https://checkip.amazonaws.com)}"
NOMBRE=nutriexpert-backend
LLAVE="${LLAVE:-vockey}"          # par de llaves que trae el Learner Lab (labsuser.pem)
TIPO="${TIPO:-t3.small}"

VPC=$(aws ec2 describe-vpcs --filters Name=isDefault,Values=true --query 'Vpcs[0].VpcId' --output text)

SG=$(aws ec2 describe-security-groups --filters Name=group-name,Values=nutriexpert-sg Name=vpc-id,Values="$VPC" \
  --query 'SecurityGroups[0].GroupId' --output text)
if [[ "$SG" == "None" ]]; then
  SG=$(aws ec2 create-security-group --group-name nutriexpert-sg --vpc-id "$VPC" \
    --description "NutriExpert: SSH solo desde mi IP y microservicios 8081-8083" --query GroupId --output text)
  aws ec2 authorize-security-group-ingress --group-id "$SG" --protocol tcp --port 8081-8083 --cidr 0.0.0.0/0 >/dev/null
fi
# SSH solo desde MI_IP (si ya estaba la regla, se ignora el error de duplicado). El 3306 nunca se abre.
aws ec2 authorize-security-group-ingress --group-id "$SG" --protocol tcp --port 22 --cidr "${MI_IP}/32" >/dev/null 2>&1 || true

IID=$(aws ec2 describe-instances --filters Name=tag:Name,Values="$NOMBRE" \
  Name=instance-state-name,Values=pending,running,stopping,stopped \
  --query 'Reservations[0].Instances[0].InstanceId' --output text)
if [[ "$IID" == "None" ]]; then
  AMI=$(aws ssm get-parameter --name /aws/service/canonical/ubuntu/server/24.04/stable/current/amd64/hvm/ebs-gp3/ami-id \
    --query Parameter.Value --output text)
  IID=$(aws ec2 run-instances --image-id "$AMI" --instance-type "$TIPO" --key-name "$LLAVE" \
    --security-group-ids "$SG" \
    --block-device-mappings 'DeviceName=/dev/sda1,Ebs={VolumeSize=20,VolumeType=gp3}' \
    --tag-specifications "ResourceType=instance,Tags=[{Key=Name,Value=$NOMBRE}]" \
    --query 'Instances[0].InstanceId' --output text)
else
  aws ec2 start-instances --instance-ids "$IID" >/dev/null || true
fi
echo "Esperando a que la instancia $IID quede encendida..."
aws ec2 wait instance-running --instance-ids "$IID"

# Elastic IP: la IP no cambia aunque se detenga la instancia (el APK la lleva compilada).
ALLOC=$(aws ec2 describe-addresses --filters Name=tag:Name,Values="$NOMBRE" --query 'Addresses[0].AllocationId' --output text)
if [[ "$ALLOC" == "None" ]]; then
  if ALLOC=$(aws ec2 allocate-address --domain vpc \
      --tag-specifications "ResourceType=elastic-ip,Tags=[{Key=Name,Value=$NOMBRE}]" \
      --query AllocationId --output text 2>/dev/null); then
    :
  else
    ALLOC=""
  fi
fi
if [[ -n "$ALLOC" ]]; then
  aws ec2 associate-address --instance-id "$IID" --allocation-id "$ALLOC" >/dev/null
  IP=$(aws ec2 describe-addresses --allocation-ids "$ALLOC" --query 'Addresses[0].PublicIp' --output text)
  TIPO_IP="Elastic IP (fija)"
else
  IP=$(aws ec2 describe-instances --instance-ids "$IID" --query 'Reservations[0].Instances[0].PublicIpAddress' --output text)
  TIPO_IP="IP pública normal (CAMBIA si se detiene la instancia: no se pudo crear Elastic IP)"
fi

echo
echo "LISTO  instancia=$IID  tipo=$TIPO  sg=$SG"
echo "IP=$IP   ($TIPO_IP)"
