RailCar myGetCar(int i)
{/*ALCODESTART::1796332177712*/
return (RailCar) getCar(i);
/*ALCODEEND*/}

double getLengthToCarMETER(int numCars,boolean fromFront,boolean includeLocos)
{/*ALCODESTART::1796332177714*/

double lengthMeters = 0;
if(fromFront){
	int carIndex = 0;
	int carCount = 0;
	while(carCount < numCars){
		RailCar car = (RailCar) getCar(carIndex);
		lengthMeters += car.getLength(METER);
		carIndex++;
		if(!car.isEngine){
			carCount++;
			continue;
		}
		if((car.isEngine && includeLocos)){
			carCount++;
		}
	}
}
else{

	int carIndex = size()-1;
	int carCount = 0;
	while(carCount < numCars){
		RailCar car = (RailCar) getCar(carIndex);
		lengthMeters += car.getLength(METER);
		carIndex--;
		if(!car.isEngine){
			carCount++;
			continue;
		}
		if((car.isEngine && includeLocos)){
			carCount++;
		}
	}
}
return lengthMeters;
/*ALCODEEND*/}

double highlightCar(int index,boolean yes)
{/*ALCODESTART::1796332177716*/
((RailCar)getCar(index)).highlightCar(yes);
/*ALCODEEND*/}

double highlightCar(int index,boolean yes,Color color)
{/*ALCODESTART::1796332177718*/
((RailCar)getCar(index)).highlightCar(yes, color);
/*ALCODEEND*/}

double recordTime()
{/*ALCODESTART::1796332177720*/
double duration = time(HOUR)-startTime;
startTime=0;
return duration;
/*ALCODEEND*/}

