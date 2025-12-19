package emdoor.test.factory;

interface IFactoryTestListener {

  void onTestResult(int requestId,String name,boolean pass,in Map<String,String> result);
}