Train myGetTrain()
{/*ALCODESTART::1796332177434*/
return (Train) getTrain();
/*ALCODEEND*/}

double function()
{/*ALCODESTART::1796332177436*/
return 118.0; /// (main.unloadTimePerCut*60/30);
/*ALCODEEND*/}

double highlightCar(boolean yes)
{/*ALCODESTART::1796332177438*/
boxHighlight.setVisible(yes);
/*ALCODEEND*/}

double headLight(boolean yes)
{/*ALCODESTART::1796332177440*/
boxHighlight.setVisible(yes);
boxHighlight.setFillColor(Color.green);
/*ALCODEEND*/}

double tailLight(boolean yes)
{/*ALCODESTART::1796332177442*/
boxHighlight.setVisible(yes);
boxHighlight.setFillColor(Color.red);
/*ALCODEEND*/}

double getCar(int index)
{/*ALCODESTART::1796332177444*/
return (RailCarForUnloading) super(index);
/*ALCODEEND*/}

double showEngineNumber()
{/*ALCODESTART::1796332177446*/
engineNumber = ++main.engineCount;
engineNumberText.setVisible(true);
engineNumberText.setText(String.valueOf(engineNumber));
/*ALCODEEND*/}

double highlightCar(boolean yes,Color color)
{/*ALCODESTART::1796332177448*/
boxHighlight.setVisible(yes);
//boxHighlight.setFillColor(color);
boxHighlight.setFillColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 85));
/*ALCODEEND*/}

